# RecallBox Backend

Spring Boot 3.5 · Java 21 · Maven · PostgreSQL + pgvector · Docker · Google OAuth 2.0 · Ollama (Offline) · Gemini AI (Cloud).

REST API powering the **RecallBox** AI Personal Knowledge Management system (`/api/v1`).

- **Live Frontend:** [recall-box-ai-knowlege-vault.vercel.app](https://recall-box-ai-knowlege-vault.vercel.app)
- **Live Backend API:** `https://recallbox-ai-knowlege-vault.onrender.com/api/v1`

---

## Key Features

- **Dual AI Provider Support (`AI_PROVIDER`):** Switch seamlessly between 100% offline local inference (**Ollama**: `qwen3.5:4b` + `nomic-embed-text`) and free-tier cloud inference (**Google Gemini**: `gemini-3.5-flash-lite` + `gemini-embedding-001`).
- **RAG Knowledge Assistant:** Grounded conversational chat with semantic vector search over saved resources and `[n]` citations.
- **Dual Partial HNSW Vector Indexes:** PostgreSQL `pgvector` indexes supporting both **768-dim** (Ollama) and **1536-dim** (Gemini) embeddings side by side without conflicts.
- **Durable Async Processing:** Background worker pipeline (`EXTRACT` → `SUMMARIZE` → `EMBED`) with `FOR UPDATE SKIP LOCKED`.
- **Secure Authentication:** Google OAuth 2.0 login, stateless JWT access tokens, and rotated HttpOnly refresh-token cookies.
- **SSRF-Hardened Extraction:** Safe URL fetching with HTML, GitHub, and YouTube content extractors.

---

## 1. Run Locally (Windows)

### Prerequisites
- Java 21, Maven 3.9.x, PostgreSQL with `pgvector`
- **Ollama** (optional, for 100% offline local mode)
- **Docker Desktop** (optional, for containerized DB or integration tests)

### 1.1 Pull Local Ollama Models (Offline Mode)
```powershell
ollama pull qwen3.5:4b
ollama pull nomic-embed-text
```

### 1.2 Set Up PostgreSQL Database (pgAdmin → Query Tool)
```sql
CREATE ROLE recallbox LOGIN PASSWORD 'change-me';
CREATE DATABASE recallbox OWNER recallbox;
-- connect to the new database, then (as superuser):
CREATE EXTENSION IF NOT EXISTS vector;
```
Flyway automatically manages and runs all schema migrations on startup (`classpath:db/migration`).

### 1.3 Google OAuth Setup
1. Open Google Cloud Console → **APIs & Services** → **Credentials** → **OAuth client ID** (**Web application**).
2. Add the authorized redirect URI:
   - Local: `http://localhost:8080/api/v1/auth/google/callback`
   - Production: `https://recallbox-ai-knowlege-vault.onrender.com/api/v1/auth/google/callback`
3. Copy the Client ID and Client Secret into your `.env`.

### 1.4 Environment Configuration
Copy `.env.example` to `.env` (`.env` is git-ignored; nothing sensitive has a default):

| Variable | Required | Purpose |
| :--- | :--- | :--- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | yes | PostgreSQL JDBC connection |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | yes | Google OAuth 2.0 login |
| `JWT_SECRET` | yes | ≥ 32 chars; signs access tokens |
| `AI_PROVIDER` | no | `ollama` (local default) or `gemini` (cloud) |
| `OLLAMA_BASE_URL` | no | default `http://localhost:11434` |
| `OLLAMA_SUMMARY_MODEL`, `OLLAMA_ASSISTANT_MODEL` | no | default `qwen3.5:4b` |
| `OLLAMA_EMBEDDING_MODEL`, `OLLAMA_EMBEDDING_DIMENSIONS` | no | default `nomic-embed-text`, `768` |
| `GEMINI_API_KEY` | cloud | Required when `AI_PROVIDER=gemini` |
| `GEMINI_SUMMARY_MODEL`, `GEMINI_ASSISTANT_MODEL` | no | default `gemini-3.5-flash-lite` |
| `GEMINI_EMBEDDING_MODEL`, `GEMINI_EMBEDDING_DIMENSIONS` | no | default `gemini-embedding-001`, `1536` |
| `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS` | prod | Vercel URL (default `http://localhost:5173`) |
| `COOKIE_SECURE`, `COOKIE_SAME_SITE`, `COOKIE_DOMAIN` | prod | Set `COOKIE_SECURE=true` and `COOKIE_SAME_SITE=None` for cross-site HTTPS |
| `GITHUB_TOKEN` | no | Higher GitHub API limits for GitHub resources |
| `SWAGGER_ENABLED` | no | Set `false` in production |

*(Note: Spring does not read `.env` natively. Run via `.\scripts\run-dev.ps1` in PowerShell, or configure variables in your IDE / Render dashboard.)*

### 1.5 Build & Run
```powershell
cd recallbox-backend
mvn clean test                 # run unit tests
.\scripts\run-dev.ps1          # loads .env and starts Spring Boot
```
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON:** `/v3/api-docs`
- **Health Check:** `http://localhost:8080/actuator/health`

---

## 2. Deployment Architecture (Free-Tier Cloud)

- **Frontend (Vercel):** React + Vite + Tailwind CSS with `vercel.json` SPA rewrite rules and `VITE_USE_MOCK_API=false`.
- **Backend (Render via Docker):** Containerized Spring Boot API built from the repository `Dockerfile` with `AI_PROVIDER=gemini`.
- **Database (Neon PostgreSQL):** Serverless PostgreSQL (`neondb`) with `pgvector` and Flyway migrations.

---

## 3. Code Structure

```text
controller/   REST endpoints (thin) ── dto/ request & response records
service/      business logic, ownership checks, transactions
repository/   Spring Data JPA + JDBC (chunks/embeddings/content)
entity/       JPA entities + enums (mirror Flyway migrations)
security/     JWT, refresh-token rotation, Google OAuth handlers, CORS, rate limit
exception/    ApiException + GlobalExceptionHandler
config/       typed properties, OpenAPI, startup DB verifier
ai/           provider interfaces + ollama/ & gemini/ implementations
extraction/   SSRF-safe fetcher, HTML / GitHub / YouTube extractors
processing/   durable job worker, pipeline, text chunker
```

### Resource Processing Pipeline
```text
POST /resources ─► row (QUEUED) + EXTRACT job in one transaction ─► 201 immediately
worker: EXTRACT (fetch, clean, metadata) ─► SUMMARIZE (3 bullets + tags) ─► EMBED (chunks → pgvector)
status: QUEUED → PROCESSING → READY | PARTIAL | FAILED
assistant (RAG): embed question → cosine search (user-scoped SQL) → grounded answer with [n] citations
```

---

## 4. API Surface (under `/api/v1`)

- **Auth:** `GET /auth/google`, `GET /auth/google/callback`, `POST /auth/refresh`, `POST /auth/logout`
- **Users:** `GET|DELETE /users/me`
- **Resources:** `GET|POST /resources`, `GET|PATCH|DELETE /resources/{id}`, `POST /resources/{id}/process`, `GET /resources/{id}/summary|status`
- **Tags:** `GET /tags`, `POST /resources/{id}/tags`, `DELETE /resources/{id}/tags/{tagId}`
- **Collections:** `GET|POST /collections`, `GET|PATCH|DELETE /collections/{id}`, `POST|DELETE /collections/{id}/resources/{resourceId}`
- **Favorites:** `GET /favorites`, `PUT|DELETE /resources/{id}/favorite`
- **Search:** `GET /search`, `POST /search/semantic`
- **Assistant:** `GET|POST /assistant/conversations`, `GET|PATCH|DELETE /assistant/conversations/{id}`, `POST /assistant/conversations/{id}/messages`

---

## 5. Security Notes

- User identity always comes from the verified JWT; all queries are owner-scoped (unknown/foreign IDs return `404`).
- Refresh tokens are opaque, hashed at rest, rotated, and protected by reuse detection and HttpOnly cookies.
- URL fetching is SSRF-hardened (`recallbox.extraction.allow-private-addresses` stays `false` outside tests).
- Secrets are injected strictly via environment variables; API keys and prompts are never logged.