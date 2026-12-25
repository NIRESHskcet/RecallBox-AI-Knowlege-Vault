# RecallBox Frontend: Backend Integration Handoff

Audience: the developer implementing the Spring Boot backend.
Sources of truth: `openapi.yaml`, `rest-api-contracts.md`, `schema.sql`, `database-design.md`, `application-architecture.md`, `V1 Feature Requirements.docx` (unchanged). Where they disagree, see section 17: nothing was resolved silently.

Legend: **[OA]** endpoint is in `openapi.yaml`. **[REST]** endpoint/field is only in `rest-api-contracts.md`. Frontend code marks REST-only calls with a comment in `src/services/contracts.ts` / `src/services/real/index.ts`.

## 1. Frontend architecture

React 18 + TypeScript + Vite + React Router 6 + Tailwind (design tokens in `src/styles/index.css`).

```
src/
  config/env.ts            only place that reads import.meta.env
  types/api.ts             all DTOs (mirrors OpenAPI + REST doc)
  services/
    client.ts              fetch wrapper: base URL, JSON, errors, bearer token, 401 -> refresh -> retry once
    contracts.ts           service interfaces (Auth/User/Resource/Collection/Favorite/Search/Assistant)
    real/index.ts          HTTP implementations
    index.ts               switch: VITE_USE_MOCK_API ? mock : real
  mocks/                   db.ts (seed + localStorage) and mockServices.ts, never imported by real services
  contexts/                Auth, Theme, Toast, Favorites
  hooks/useAsync.ts        data loading + silent polling while resources are QUEUED/PROCESSING
  components/ pages/ routes/ utils/
```

React never talks to PostgreSQL or OpenAI. All data goes through `services/`.

## 2. API endpoints consumed by each page

| Page | Calls |
|---|---|
| Login / Register (`/login`, `/register`) | `GET /auth/google` [OA] (top-level redirect) |
| OAuth return (`/auth/callback`) | `POST /auth/refresh` [OA], `GET /users/me` [OA] |
| App boot (any protected route) | `POST /auth/refresh` (only if no in-memory token), `GET /users/me` |
| Home (`/app`) | `GET /resources?page&size&sort` (recent; sort is [REST]), `GET /resources?size=1` (total count), `GET /collections`, `GET /favorites`, `POST /resources` |
| Add Resource modal | `POST /resources`, `GET /collections` |
| Resource detail | `GET /resources/{id}` (polled every 3 s while in flight), `GET /resources/{id}/summary` (only if detail has no `summary`), `PATCH /resources/{id}`, `DELETE /resources/{id}`, `POST /resources/{id}/process`, `PUT/DELETE /resources/{id}/favorite`, `POST /collections/{cid}/resources/{rid}` [REST] |
| Collections | `GET /collections`, `POST /collections`, `GET /collections/{id}` [REST], `PATCH /collections/{id}` [REST], `DELETE /collections/{id}` [REST], `GET /resources?collectionId=` [REST], `POST/DELETE /collections/{cid}/resources/{rid}` [REST] |
| Favorites | `GET /favorites?size=100`, `PUT/DELETE /resources/{id}/favorite` |
| Search | `GET /search?q&page&size`, `GET /resources?q&type&status&page&size` (when a filter is set), `POST /search/semantic` |
| Assistant | `GET /assistant/conversations`, `POST /assistant/conversations`, `GET /assistant/conversations/{id}` [REST], `POST /assistant/conversations/{id}/messages` |
| Profile | none (reads `GET /users/me` from auth state) |
| Settings | `DELETE /users/me` |
| Logout | `POST /auth/logout` |

Not called by the frontend (documented only in REST): `/resources/{id}/status`, `/dashboard/summary`, `/jobs/{id}`, `/tags`, `/resources/{id}/tags*`, `/users/me/export`, `PATCH/DELETE /assistant/conversations/{id}`.

## 3. Request / response DTOs

Authoritative TypeScript: `src/types/api.ts`. Summary:

- `Resource`: `id, title, url|null, resourceType, processingStatus, extractionStatus, aiStatus, createdAt` plus optional `description, sourceDomain, sourceAuthor, thumbnailUrl, tags[], collections[], summary{text}, updatedAt`.
- `Page<T>`: `items, page (0-based), size, totalItems, totalPages, hasNext`.
- `CreateResourceRequest`: URL resource `{ url, title?, description?, collectionIds? }`; note `{ resourceType:"NOTE", title, content, collectionIds? }`. The URL form never sends `resourceType`; the backend detects it.
- `UpdateResourceRequest`: `{ title?, description? }`.
- `Collection`: `{ id, name, description?, resourceCount?, createdAt? }`.
- `SemanticHit`: `{ resourceId, title, snippet, score, url }`.
- `AskResponse`: `{ userMessage, assistantMessage, sources[] }`; source: `{ resourceId, chunkId, title, url, excerpt, citationLabel }`.
- `ApiErrorBody`: per REST doc section 1 (`timestamp, status, code, message, path, fieldErrors[], traceId`) plus optional `existingResourceId` on 409.

## 4. Authentication workflow

1. User clicks **Continue with Google**: browser navigates (not fetch) to `{API}/auth/google`; backend 302s to Google.
2. Backend callback validates the Google identity, upserts `users` by `google_subject`, sets the HttpOnly refresh cookie, and redirects the browser to the frontend.
3. Frontend route `/auth/callback` (assumed path, see 17) calls `POST /auth/refresh` (cookie) then `GET /users/me`. No tokens are ever read from the URL.
4. Protected routes (`/app/**`) wait for session restore, then render or redirect to `/login` (remembering the originating path).
5. Only Google sign-in exists. There is **no password login or registration**; `/register` is the same Google flow with sign-up copy.

## 5. JWT handling

- Access token is held **in memory only** (`tokenStore`), never in localStorage/sessionStorage.
- Sent as `Authorization: Bearer <token>` and every request uses `credentials: "include"` for the refresh cookie.
- On `401` the client calls `POST /auth/refresh` once (single-flight). If the body is JSON with `accessToken`, it is stored. If the backend uses cookie-only sessions, nothing is stored and the cookie authenticates requests. After a successful refresh the original request is retried once; on failure the app clears state and shows the "Your session has expired" screen.
- The frontend never holds Google or OpenAI secrets.

## 6. Resource upload workflow

**Not implemented against the backend.** No document defines an upload endpoint, a screenshot resource type (`resource_type` CHECK allows only ARTICLE, WEBSITE, GITHUB, YOUTUBE, NOTE) or limits. The Screenshot tab validates a chosen file locally (PNG/JPEG/WebP, 10 MB, a UI-only limit), shows a preview, explains that upload is unavailable, and disables submission. Nothing is sent and no success is faked. If screenshots are wanted in V1, the contract needs: endpoint, resource type, storage flow (`resource_snapshots`), limits.

## 7. Resource extraction status handling

`processingStatus` (QUEUED, PROCESSING, READY, PARTIAL, FAILED) drives badges everywhere; `extractionStatus` / `aiStatus` are shown on the detail page (SKIPPED supported). While any visible resource is QUEUED/PROCESSING the UI silently re-fetches (4 s on lists, 3 s on detail). Detail shows: PARTIAL = "usable, optional steps failed"; FAILED = failure message; **Reprocess** (`POST /resources/{id}/process` with `{ "mode": "REPROCESS" }`, expects 202 `QueuedJob`). `POST /resources` must return 201 immediately with all statuses `QUEUED`.

## 8. Collection workflow

List cards with client-side search/sort (name, size, recent); side panel shows member resources via `GET /resources?collectionId=`. Create/rename/delete and add/remove membership use the [REST]-only endpoints (204). Deleting a collection keeps its resources. Duplicate names must return 409.

## 9. Favorites workflow

`PUT/DELETE /resources/{id}/favorite` (idempotent, 204), optimistic UI with rollback on error. `GET /favorites` returns a standard page of resources. Because the `Resource` DTO has no favorite flag, the app loads the first 100 favorites to know which stars to fill (see 17).

## 10. Search workflow

Keyword mode: `GET /search` (no filters). With a type/status filter the frontend uses `GET /resources?q=&type=&status=` instead. Semantic mode: `POST /search/semantic {query,page,size}`; shows `score` as "Similarity" and never as a percentage. Query is debounced 350 ms; state lives in the URL (`q, mode, type, status, page`).

## 11. AI assistant workflow

New conversation is created lazily on the first question (`POST /assistant/conversations`), then `POST .../messages` (synchronous 200). Sources render as links to `/app/resources/{resourceId}`. History opens via `GET /assistant/conversations/{id}` [REST], assumed `{ id, title, createdAt, messages: ChatMessage[] }` where messages may carry `sources`. Errors keep the user's text in the input for retry.

## 12. Database entity to DTO to React type mapping

| PostgreSQL | Spring DTO (per contracts) | `src/types/api.ts` |
|---|---|---|
| `users` (`google_subject` never exposed) | `User` (`displayName` from `display_name`, `avatarUrl`) | `User` |
| `resources` (+ `source_domain, source_author, thumbnail_url, description`; `extracted_content`, `content_hash`, `deleted_at` never exposed) | `Resource` | `Resource` |
| `resources.processing_status / extraction_status / ai_status` | enums | `ProcessingStatus`, `StepStatus` |
| `resource_summaries` (latest by `created_at`) | `Summary{text}` / `Resource.summary` | `Summary` |
| `tags` + `resource_tags` | `Tag{id,name,origin}` | `Tag` |
| `collections` (+ count of `resource_collections`) | `Collection{resourceCount}` | `Collection` |
| `favorites` | (membership only) `GET /favorites` -> `Page<Resource>` | n/a |
| `processing_jobs` | `QueuedJob` | `QueuedJob` |
| `resource_chunks` + `embeddings` | `SemanticHit` (never raw vectors) | `SemanticHit` |
| `conversations` | `Conversation` | `Conversation` |
| `messages` | `ChatMessage` | `ChatMessage` |
| `message_sources` | `AssistantSource` | `AssistantSource` |
| `refresh_tokens` | none (cookie) | none |

## 13. Environment variables

```
VITE_API_BASE_URL=http://localhost:8080/api/v1   # includes /api/v1 (OpenAPI servers[1])
VITE_USE_MOCK_API=true                           # false to call the backend
```

## 14. CORS requirements

Allow the frontend origin only (dev: `http://localhost:5173`), `Access-Control-Allow-Credentials: true` (cookies), methods GET/POST/PUT/PATCH/DELETE/OPTIONS, headers `Authorization, Content-Type, Accept`. Cookies need `SameSite`/`Secure` chosen to suit your deployment (same-site subdomains recommended). The refresh/logout endpoints need CSRF protection; the frontend does not currently send a CSRF header because none is specified.

## 15. Error response expectations

Standard body from REST doc section 1. The frontend uses: `message` (shown to users), `fieldErrors[].field` (mapped to form fields: `url, title, content, name, description`), `code`, `status`. Handling: 400 field errors, 401 refresh then session-expired, 404 "not found", 409 duplicate URL (`RESOURCE_ALREADY_EXISTS`, plus `existingResourceId` if available for a "view existing" link), 429 "slow down", 5xx generic message. Network failure is surfaced as status 0 `NETWORK_ERROR`. Never return stack traces.

## 16. Backend functionality still required

Everything: the Spring Boot API does not exist yet. Notably: Google OAuth + session/refresh cookies; resource CRUD with SSRF-safe extraction (web/GitHub/YouTube), job queue (`FOR UPDATE SKIP LOCKED`), summaries, tags, chunking + embeddings (pgvector), keyword + semantic search, RAG assistant with citations, collections/favorites, account deletion (async, object-storage cleanup), and the REST-only endpoints listed in 2. The richer extraction in the requirements doc (images, links, quotes, downloadable files, language/OpenGraph) has no schema or API representation yet.

## 17. Contradictions, gaps and unresolved decisions

Authentication
1. **Login methods.** Requirements: Google *and* GitHub, a username/password login form, *and* "without storing passwords". Architecture/OpenAPI/REST/`schema.sql` (`google_subject` only): Google only. Frontend implements Google only. The requested email/username + password login and registration pages cannot be built without endpoints, and the schema has no username or password column.
2. **Token delivery undefined.** No login response DTO; `/auth/refresh` 200 has no schema; REST says "Prefer HttpOnly cookie or one-time exchange code". Frontend: cookie plus optional `accessToken` in the refresh body.
3. **Logout auth.** OpenAPI marks `/auth/logout` bearer-secured; REST says refresh cookie.
4. **Callback redirect target and error params** are unspecified. Assumed `/auth/callback` and `/login?error=access_denied|cancelled|invalid`.

Contract mismatches
5. **OpenAPI lacks endpoints that REST defines** (list in 2). Frontend calls the [REST] ones it needs (collection membership/rename/delete/detail, `collectionId` filter, conversation detail). Decide whether OpenAPI or the REST doc is canonical, then align the other.
6. `/resources?collectionId`, `sort`, `favorite`, `tag` exist only in REST.
7. **Two keyword endpoints** (`GET /search` vs `GET /resources?q`) with different filters. `/search` response items are unspecified (assumed Resource fields plus `snippet`, `matchType`).
8. **Resource DTO.** OpenAPI `Resource` omits tags, summary, collections, description, thumbnail (REST detail has them; list only "optional summary preview"). `extractionStatus`/`aiStatus` are plain strings in OpenAPI but enums (incl. SKIPPED) in SQL.
9. **No `isFavorite` on Resource**; the frontend derives it from the first 100 favorites. Recommend adding `isFavorite` to list/detail items.
10. **List shapes** for `GET /collections` and `GET /assistant/conversations` are unspecified (frontend accepts array or page). `Collection` has no `updatedAt`/category/icon although the design shows "Updated 2h ago", category chips and icons (UI shows created time and derives a decorative icon from the id).
11. **409 shape**: error table says `CONFLICT`, resources section says `RESOURCE_ALREADY_EXISTS`; the existing-ID field name is unspecified (assumed `existingResourceId`).
12. `POST /resources/{id}/process` body `{mode}` appears only in REST.

Product scope
13. **Resource types.** Requirements put GitHub and articles "only under Website"; schema/OpenAPI have five types. Frontend follows schema (shows Article/Website/GitHub/YouTube/Note).
14. **Semantic search**: "Future Enhancement" in Requirements, V1 in Architecture. UI is built; backend decides.
15. **Summary**: Requirements say a summary "strictly less than 10,000 words"; Architecture/schema define a three-bullet summary. Frontend renders bullets.
16. **Screenshots**: requested in the task and shown in the design, but absent from the API/schema (see 6).
17. **Features in the design images with no API**: edit name / update profile / avatar upload, connected devices, Export Vault (REST has `/users/me/export`, response format unspecified), "Automatic AI tagging" toggle, default view, collection categories, PDF/Markdown item types, reading time. These are omitted, read-only, or (start page, theme, list/grid) stored locally in the browser.
18. **Privacy copy.** The design mentions end-to-end/zero-knowledge encryption and Argon2id/AES-256-GCM. The architecture sends page content to OpenAI and stores plaintext chunks, so those claims are **not** reproduced. Please decide the real privacy statement.
19. **Delete semantics**: schema has `deleted_at` (soft delete) while REST says delete removes data; account deletion returns 202 (async) while Requirements say "permanently removes".
20. **Stack/version drift**: task says Java 17; Architecture says Java 21. Task example base URL `.../api`; OpenAPI uses `.../api/v1` (frontend uses `/api/v1`).
21. Dashboard nav in Requirements ("Top: Collections, favorites") conflicts with the task/screenshots (sidebar Home/Collections/Favorites, bottom Profile/Logout/Settings). Frontend follows the screenshots; the AI assistant is reached from the header "Ask AI" button and Home.
