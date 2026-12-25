# RecallBox Backend

Spring Boot 3.5 · Java 21 · Maven · PostgreSQL + pgvector · Google OAuth · Gemini AI. REST API for the RecallBox React frontend (`/api/v1`).

> **Status: written but not yet compiled or run.** The code was produced in an environment without Maven Central access, so nothing has been compiled or tested end-to-end. See [`BACKEND-PROGRESS.md`](BACKEND-PROGRESS.md) for exactly what is and is not verified, and run the checklist in section 1 below first.

## 1. First run on your machine (Windows)

Prerequisites: Java 21, Maven 3.9.x, a PostgreSQL server with pgvector (your PostgreSQL 19 + pgvector 0.8.7 in pgAdmin is fine), Docker Desktop *(optional, only for the integration tests)*.

```powershell
cd recallbox-backend
java -version          # 21
mvn -v                 # 3.9.x
mvn clean test         # unit tests (no database/Docker needed): fix any compile error first
mvn clean verify       # also runs the Testcontainers suite when Docker is running (skipped otherwise)
```
If a dependency version cannot be resolved (e.g. Spring Boot `3.5.16`), use the newest `3.5.x` in `pom.xml`.

### Database (once, in pgAdmin → Query Tool)
```sql
CREATE ROLE recallbox LOGIN PASSWORD 'change-me';
CREATE DATABASE recallbox OWNER recallbox;
-- connect to the new database, then (as superuser):
CREATE EXTENSION IF NOT EXISTS vector;
```
Flyway creates all tables on first start (`V1__initial_schema.sql`). On startup the app logs the real PostgreSQL and pgvector versions and **refuses to start** if pgvector is missing or `embeddings.embedding` is not `vector(1536)`.

### Google OAuth
Google Cloud Console → *APIs & Services* → *Credentials* → *OAuth client ID* → type **Web application**.
Authorised redirect URI: `http://localhost:8080/api/v1/auth/google/callback`. Put the client id/secret into `.env`.

### Configuration
Copy `.env.example` to `.env` and fill it in (`.env` is git-ignored; nothing sensitive has a default):

| Variable | Required | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | yes | PostgreSQL connection |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | yes | OAuth login |
| `JWT_SECRET` | yes | ≥ 32 chars; signs access tokens |
| `GEMINI_API_KEY` | for AI | Without it the app runs but summaries/embeddings/assistant/semantic search report "not configured" |
| `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS` | no | default `http://localhost:5173` |
| `COOKIE_SECURE`, `COOKIE_SAME_SITE`, `COOKIE_DOMAIN` | prod | refresh-cookie attributes |
| `GEMINI_SUMMARY_MODEL`, `GEMINI_ASSISTANT_MODEL`, `GEMINI_EMBEDDING_MODEL`, `GEMINI_EMBEDDING_DIMENSIONS` | no | model names (defaults `gemini-3.5-flash-lite`, `gemini-3.8-flash`, `gemini-embedding-001`, `1536`) |
| `GEMINI_SUMMARY_RPM`, `GEMINI_ASSISTANT_RPM`, `GEMINI_EMBEDDING_RPM` | no | client-side pacing (defaults 10 / 5 / 60): **set from your own AI Studio limits** |
| `GITHUB_TOKEN` | no | higher GitHub API limits for GitHub resources |
| `SWAGGER_ENABLED` | no | set `false` in production |

Spring does not read `.env` itself. In PowerShell: `.\scripts\run-dev.ps1` (loads `.env`, then runs `mvn spring-boot:run`). In an IDE, copy the variables into the run configuration.

### Run
```powershell
.\scripts\run-dev.ps1          # or: mvn spring-boot:run   (variables already set)
```
- Swagger UI: http://localhost:8080/swagger-ui.html · OpenAPI JSON: `/v3/api-docs`
- Health: http://localhost:8080/actuator/health

### Connect the frontend
In `recallbox-frontend/.env`: `VITE_USE_MOCK_API=false` and `VITE_API_BASE_URL=http://localhost:8080/api/v1`, then `npm run dev` and click **Continue with Google**.

No Docker database? `docker compose up -d` (needs `DB_PASSWORD`) starts `pgvector/pgvector:pg17` locally; set `PGVECTOR_IMAGE` for another version.

## 2. Architecture

```
controller/   REST endpoints (thin) ── dto/ request & response records
service/      business logic, ownership checks, transactions
repository/   Spring Data JPA + JDBC (chunks/embeddings/content)
entity/       JPA entities + enums (mirror V1__initial_schema.sql)
security/     JWT, refresh-token rotation, Google OAuth handlers, CORS, rate limit, error writers
exception/    ApiException + GlobalExceptionHandler (documented error body)
config/       typed properties, OpenAPI, startup DB verifier
ai/           provider interfaces + gemini/ implementation (the only vendor-specific code)
extraction/   SSRF-safe fetcher, HTML / GitHub / YouTube extractors, URL canonicalisation
processing/   durable job worker, pipeline, text chunker
```

Resource flow:
```
POST /resources ─► row (QUEUED) + EXTRACT job in one transaction ─► 201 immediately
worker: EXTRACT (fetch, clean, metadata) ─► SUMMARIZE (Gemini: 3 bullets + tags) ─► EMBED (chunks → Gemini embeddings → pgvector)
status: QUEUED → PROCESSING → READY | PARTIAL | FAILED      (extractionStatus / aiStatus tracked separately)
semantic search / assistant: embed question → cosine search scoped to the user inside the SQL → (assistant) grounded answer with [n] citations
```
Swapping AI vendors: implement `TextGenerationProvider` and `EmbeddingProvider`, mark them `@Primary` (or remove the Gemini beans), keep `dimensions` equal to the `vector(1536)` column or add a migration and re-embed.

## 3. API surface (all under `/api/v1`)

Auth: `GET /auth/google`, `GET /auth/google/callback` (Google redirects here), `POST /auth/refresh`, `POST /auth/logout` · Users: `GET|DELETE /users/me` · Resources: `GET|POST /resources`, `GET|PATCH|DELETE /resources/{id}`, `POST /resources/{id}/process`, `GET /resources/{id}/summary|status` · Tags: `GET /tags`, `POST /resources/{id}/tags`, `DELETE /resources/{id}/tags/{tagId}` · Collections: `GET|POST /collections`, `GET|PATCH|DELETE /collections/{id}`, `POST|DELETE /collections/{id}/resources/{resourceId}` · Favorites: `GET /favorites`, `PUT|DELETE /resources/{id}/favorite` · Search: `GET /search`, `POST /search/semantic` · Assistant: `GET|POST /assistant/conversations`, `GET|PATCH|DELETE /assistant/conversations/{id}`, `POST /assistant/conversations/{id}/messages`.

Decisions where the contracts conflicted: [`docs/CONTRACT-DECISIONS.md`](docs/CONTRACT-DECISIONS.md). Gemini facts verified from Google's docs, and what was not: [`docs/GEMINI-VERIFICATION.md`](docs/GEMINI-VERIFICATION.md).

Quick check (after signing in through the frontend, copy the access token from the browser network tab):
```powershell
curl http://localhost:8080/api/v1/users/me -H "Authorization: Bearer <token>"
curl -X POST http://localhost:8080/api/v1/resources -H "Authorization: Bearer <token>" -H "Content-Type: application/json" -d '{\"resourceType\":\"NOTE\",\"title\":\"Hello\",\"content\":\"My first note about Spring Security.\"}'
```

## 4. Security notes
- User id always comes from the verified JWT; all queries are owner-scoped; foreign/unknown ids → `404`.
- Refresh tokens: opaque, hashed at rest, rotated, re-use detection; HttpOnly + SameSite cookie; Origin allow-list on the two cookie endpoints. Cross-site deployments need `COOKIE_SAME_SITE=None` + `COOKIE_SECURE=true`.
- URL fetching is SSRF-hardened (see `CONTRACT-DECISIONS.md` D-12). `recallbox.extraction.allow-private-addresses` must stay `false` outside tests.
- Secrets only via environment variables; API keys and prompts are never logged.
- Gemini free tier: Google may use prompts to improve products. Use a paid key for private data.

## 5. Compatibility assumptions (PostgreSQL 19 / pgvector 0.8.7)
Only long-stable features are used (`vector(1536)`, cosine `<=>`, `CAST(? AS vector)`, HNSW index, `FOR UPDATE SKIP LOCKED`, partial/expression indexes). Flyway may print "PostgreSQL 19 is newer than this version of Flyway": a warning. The integration tests default to the `pgvector/pgvector:pg17` image; set `TEST_PGVECTOR_IMAGE` to test against your exact image.

## 6. Operations
- Vector search is an exact scan scoped to one user (correct and fast at personal-vault sizes). The HNSW index from the approved schema exists but is not used by these queries; revisit if a single user stores hundreds of thousands of chunks.
- Multiple instances are safe for jobs (SKIP LOCKED). Rate limits are per instance; OAuth login needs sticky sessions for the redirect.
- Spring Boot 3.5 is out of open-source support; plan the move to 4.x (`CONTRACT-DECISIONS.md` D-1).
