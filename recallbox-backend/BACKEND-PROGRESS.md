# Backend progress

Updated 2026-11-26. **Nothing in this project has been compiled or executed.** The build environment had no access to Maven Central, no PostgreSQL and no Gemini API key. "Verified" below therefore means only what is stated in the *Evidence* column.

Legend: ✅ implemented · ⚠️ implemented with a known limitation · ⛔ not implemented · Compiled/Tested: **No** everywhere (see checklist at the bottom).

## What evidence exists
| Evidence | What it covers |
|---|---|
| `javac` parse pass over all 105 main + 16 test files | Syntax is valid Java 21. Symbols from Spring/Hibernate/etc. could not be resolved, so type-checking against real APIs did **not** happen. |
| Unresolved-symbol survey | No reference to one of *my own* classes/methods failed to resolve (only external library symbols and inherited JPA methods were unresolved). Argument/type mismatches against library APIs are **unchecked**. |
| Google documentation review | Model IDs, endpoint paths, embedding and structured-output request shapes (`docs/GEMINI-VERIFICATION.md`). No live call. |
| Frontend/handoff review | Every call in `recallbox-frontend/src/services/real/index.ts` has a matching endpoint and DTO (see mapping in `docs/CONTRACT-DECISIONS.md`). |
| 84 written tests (16 files) | **Not run.** |

## Module status
| # | Module | Status | Notes |
|---|---|---|---|
| 1 | Maven project, `application.yml`, env-based config, typed properties | ✅ | `.env.example`; no secret has a default; `JWT_SECRET`, Google client id/secret are required |
| 2 | PostgreSQL connection, Flyway `V1` migration (approved schema + hardening) | ✅ | Hibernate `ddl-auto=none` at runtime, `validate` in the integration test |
| 3 | Startup `DatabaseVerifier` (server version, pgvector version, vector dimension) | ✅ | Real-server verification for PostgreSQL 19 / pgvector 0.8.7 happens at your first start |
| 4 | Entities & repositories (JPA + JDBC for content/chunks/embeddings) | ✅ | Chunk/embedding tables intentionally not JPA-mapped |
| 5 | Error handling, request ids, JSON 401/403, validation | ✅ | Documented error body for every path |
| 6 | Google OAuth, JWT access tokens, rotating refresh cookies, Origin guard | ⚠️ | Needs your Google credentials; GitHub login and password login **not implemented** (documents contradict, schema is Google-only) |
| 7 | Users: `GET/DELETE /users/me`, async account purge | ⚠️ | `GET /users/me/export` not implemented |
| 8 | Resources: create/list/filter/sort/get/patch/delete/reprocess/summary/status | ✅ | URL canonicalisation + duplicate detection; notes |
| 9 | Collections, favorites, tags | ✅ | Frontend contract incl. REST-only endpoints |
| 10 | Content extraction: SSRF-safe fetcher, HTML, GitHub, YouTube | ⚠️ | No JS rendering, no PDFs, no YouTube transcripts; Requirements' image/link/quote/file lists not stored (no schema/API for them) |
| 11 | Background processing: durable queue, SKIP LOCKED claim, retries/backoff, stale-lock recovery, state machine | ✅ | Single pipeline EXTRACT → SUMMARIZE → EMBED |
| 12 | AI abstraction + Gemini provider (summary+tags, embeddings, assistant) | ⚠️ | Config-driven models; style fallbacks; **never exercised against the live API** |
| 13 | Embeddings → pgvector, normalised, 1536-dim | ✅ | Dimension mismatch is rejected, never stored |
| 14 | Keyword search (`/search`, filters via `/resources`) | ✅ | Body text is not keyword-searched |
| 15 | Semantic search (user-scoped SQL) | ✅ | Exact scan (see README §6) |
| 16 | Assistant with citations | ✅ | No-evidence answers skip the model; only really-cited, really-retrieved sources returned |
| 17 | Swagger/OpenAPI (springdoc) | ✅ | `/swagger-ui.html`, `/v3/api-docs`; bearer scheme |
| 18 | CORS, rate limiting, security headers (Spring defaults) | ⚠️ | Rate limits are per instance, in memory |
| 19 | Dashboard summary, job lookup endpoints | ⛔ | In the REST doc, not called by the frontend |
| 20 | Screenshot/file upload | ⛔ | No contract, no schema support |
| 21 | Tests | ⚠️ | 84 `@Test` methods written, **not run** (see below) |
| 22 | README, CONTRACT-DECISIONS, GEMINI-VERIFICATION | ✅ | |

## Tests written (not run)
- **Unit (no database, no Docker):** URL canonicalisation, SSRF classification and DNS-time refusal, HTML cleaning/metadata, GitHub/YouTube URL parsing, chunking, backoff, embedding maths + pgvector literal, Gemini text provider (request shape, API-key header, structured-output fallback, 429/5xx/403/404 mapping, truncated/blocked responses) and embedding provider (task types, dimensions, batching, normalisation, mismatch rejection) against an **in-process fake Gemini server**, summary parsing, assistant citation parsing/prompt block, paging allow-list, refresh-token rotation and re-use detection, rate limiter.
- **Integration (`ApiIntegrationTest`, needs Docker):** real PostgreSQL + pgvector, Flyway, Hibernate `validate`, security chain, ownership isolation, validation errors, duplicate-URL 409, resource/collection/favorite lifecycle, keyword search, full pipeline for a note and for a locally-served web page (fake AI), failed extraction, reprocess idempotency, vector search scoping, assistant answer + citation, account purge.

## Places most likely to need a fix on first compile/run
I wrote against APIs from memory and could not check them:
1. `spring-boot-starter-parent 3.5.16`, `springdoc 2.8.9`, `jsoup 1.20.1` versions may not exist/resolve → use the nearest available.
2. Apache HttpClient 5 builder/`DnsResolver` signatures (`SafeHttpFetcher`, `SafeDnsResolver`).
3. Spring Security DSL details (`oauth2Login` + `oauth2ResourceServer` in one chain; `loginPage` override; `redirectionEndpoint`).
4. Hibernate `validate` on `timestamptz`/`text` columns (the reason runtime uses `ddl-auto=none`).
5. Jackson/Spring `RestClient` details in `GeminiClient` (`onStatus` handler, JDK request factory timeouts).
6. JPQL/Specification constructs (`join … on`, EXISTS subqueries) in `ResourceRepository`, `ResourceSpecifications`, `CollectionRepository`.
7. Gemini request shapes against the live API (see `GEMINI-VERIFICATION.md`): look for the "retrying with style …" log lines.

## Your verification checklist
1. `mvn clean test` → fix compile errors (expect a handful, listed above are the usual suspects).
2. `mvn clean verify` with Docker running → the integration suite exercises the database, migration and pipeline.
3. Create the database + `CREATE EXTENSION vector;`, fill `.env`, run `.\scripts\run-dev.ps1`; confirm the startup log shows PostgreSQL 19 and pgvector 0.8.7 and "Vector dimension check passed".
4. Open Swagger UI, sign in through the frontend (`VITE_USE_MOCK_API=false`), save a note, wait for `READY`, then try semantic search and the assistant.
5. Save a real URL, a GitHub repo and a YouTube link; check titles, summaries and tags.
6. Confirm your AI Studio free-tier limits and set the `GEMINI_*_RPM` variables accordingly.
