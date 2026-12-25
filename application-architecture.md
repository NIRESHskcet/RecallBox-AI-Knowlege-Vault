# RecallBox – Application Architecture Document

**Status:** Initial technical baseline for review  
**Scope:** V1 MVP  
**Version:** 1.0  
**Date:** 25 November 2026

## 1. Purpose

This document describes the proposed architecture for RecallBox, an AI-powered personal knowledge vault. It explains the major application components, their responsibilities, how requests move through the system, and how resource extraction and AI features are processed.

This is an implementation blueprint, not a claim that the application has already been built.

## 2. Product scope

V1 includes:

- Google sign-in and authenticated user sessions.
- Save, view, edit and delete resources.
- Capture website/article, GitHub and YouTube URLs, plus text notes.
- URL metadata and readable-content extraction where supported.
- Collections and favorites.
- Keyword search and filters.
- AI-generated three-bullet summaries.
- AI-generated tags, with manual tag management.
- Semantic search using embeddings and pgvector.
- AI Knowledge Assistant using retrieval-augmented generation (RAG), with source references.
- Processing status, retry/reprocessing and failure visibility.
- User data isolation, account export and account deletion.

V2/V3 features such as Telegram capture, browser extension, weekly digests, knowledge graphs, learning paths and voice are outside V1 implementation.

## 3. Architecture decisions

| Concern | Decision | Reason |
|---|---|---|
| Application style | Modular monolith | Easier to build, test and deploy than microservices for an MVP |
| Frontend | React + TypeScript + Vite | Component-based UI and typed API integration |
| Backend | Java 21 + Spring Boot 3 | Mature ecosystem and clear layered structure |
| API | REST + JSON, versioned under `/api/v1` | Simple frontend/backend contract |
| Database | PostgreSQL | Relational data, transactions and full-text capabilities |
| Vector search | pgvector | Keep vector data close to resource/chunk records |
| Authentication | Google OAuth 2.0 login, backend-issued app tokens | Google verifies identity; RecallBox controls its own sessions |
| AI provider | OpenAI API behind an internal provider interface | Allows model/provider configuration without changing business logic |
| Async work | Database-backed job table + Spring worker polling | Reliable retry/status tracking without requiring a separate queue for V1 |
| File storage | S3-compatible object storage | Store snapshots and uploaded files outside relational rows |
| Deployment | Dockerized frontend/backend + managed PostgreSQL/object storage | Reproducible deployment |

### Important implementation note

Use a database-backed job queue initially. A worker claims queued jobs in short transactions using row locking (`FOR UPDATE SKIP LOCKED`), processes them outside the claim transaction, and records success/failure. This avoids introducing Redis or Kafka into the first version. If volume later requires it, a dedicated queue can be added.

## 4. High-level system architecture

```mermaid
flowchart TB
    U[User / Browser] --> FE[React + TypeScript Frontend]
    FE -->|HTTPS REST / JSON| API[Spring Boot API]
    API --> AUTH[Authentication Module]
    API --> RES[Resource Module]
    API --> ORG[Collections / Favorites / Tags]
    API --> SEARCH[Search Module]
    API --> CHAT[AI Assistant Module]
    API --> JOBS[Processing Job Module]

    AUTH --> GOOGLE[Google OAuth 2.0]
    AUTH --> DB[(PostgreSQL + pgvector)]
    RES --> DB
    ORG --> DB
    SEARCH --> DB
    CHAT --> DB
    JOBS --> DB

    WORKER[Spring Background Worker] --> DB
    WORKER --> EXTRACT[Extraction Adapters]
    EXTRACT --> WEB[Web / GitHub / YouTube Sources]
    WORKER --> AI[OpenAI API]
    WORKER --> OBJ[(S3-compatible Object Storage)]
    API --> OBJ
```

## 5. Backend module architecture

Keep one Spring Boot deployable application, but organize code by business capability. Each module should own its controllers, services, repositories, DTOs and domain rules.

```text
backend/
└── src/main/java/.../recallbox/
    ├── auth/
    │   ├── controller/
    │   ├── service/
    │   ├── security/
    │   ├── repository/
    │   └── dto/
    ├── user/
    ├── resource/
    ├── collection/
    ├── favorite/
    ├── tag/
    ├── extraction/
    ├── processing/
    ├── summary/
    ├── search/
    ├── assistant/
    ├── storage/
    ├── common/
    │   ├── exception/
    │   ├── config/
    │   └── response/
    └── RecallBoxApplication.java
```

### Module responsibilities

- **auth:** Google OAuth callback, application access/refresh tokens, logout and security filters.
- **user:** user profile, export and account deletion.
- **resource:** resource CRUD, ownership checks and resource type.
- **collection:** collection CRUD and resource membership.
- **favorite:** favorite/unfavorite and favorite listing.
- **tag:** manual and AI-generated tags and resource-tag links.
- **extraction:** adapters for article/web pages, GitHub and YouTube metadata.
- **processing:** durable job creation, claiming, retries and status transitions.
- **summary:** store and retrieve AI summaries.
- **search:** keyword and semantic search.
- **assistant:** conversations, messages, retrieval, model call and source citations.
- **storage:** upload/download/delete objects and signed URLs.
- **common:** shared security, errors, configuration and response utilities.

## 6. Frontend architecture

Suggested frontend organization:

```text
frontend/src/
├── app/                 # Router, providers, application setup
├── components/          # Shared UI components
├── features/
│   ├── auth/
│   ├── dashboard/
│   ├── resources/
│   ├── collections/
│   ├── favorites/
│   ├── search/
│   └── assistant/
├── services/            # Typed API client
├── hooks/
├── types/
└── utils/
```

The frontend must not call OpenAI directly. It calls RecallBox's backend API. API secrets and Google client secrets must never be placed in browser code.

## 7. Authentication and authorization

1. User selects **Continue with Google**.
2. Browser is redirected to the backend's Google OAuth authorization flow.
3. Google authenticates the user and redirects to the backend callback.
4. Backend validates the OAuth response and identifies the Google account using its stable subject identifier (`sub`).
5. Backend creates or updates the RecallBox user record.
6. Backend establishes an application session and returns/sets the application's tokens.
7. Frontend calls protected APIs with the access token.
8. Backend security filter validates the token and resolves the user identity.
9. Every user-owned query is scoped by the authenticated user's ID.

Recommended production approach: short-lived access token and rotating refresh token in a Secure, HttpOnly, SameSite cookie. Avoid storing long-lived refresh tokens in localStorage. Configure CSRF protection appropriately for cookie-based refresh/logout endpoints.

Never trust a `userId` supplied by the frontend to determine ownership. Derive the user from the authenticated principal.

## 8. Resource capture and extraction workflow

```mermaid
sequenceDiagram
    actor User
    participant UI as React UI
    participant API as Spring API
    participant DB as PostgreSQL
    participant Worker as Background Worker
    participant Extract as Extraction Adapter

    User->>UI: Submit URL or note
    UI->>API: POST /api/v1/resources
    API->>API: Validate input and ownership
    API->>DB: Insert resource (QUEUED)
    API->>DB: Insert extraction job
    API-->>UI: 201 Created + resource ID/status
    Worker->>DB: Claim queued job
    Worker->>Extract: Extract metadata/content
    Extract-->>Worker: Normalized extraction result
    Worker->>DB: Save content and mark extraction complete
```

### Resource processing states

Use a controlled state machine:

- `QUEUED`: accepted and waiting for a worker.
- `PROCESSING`: a worker currently owns the job.
- `READY`: extraction and required V1 AI steps completed.
- `PARTIAL`: resource is usable but one or more optional steps failed.
- `FAILED`: processing could not complete after retry policy.

A resource can have separate extraction and AI processing jobs. Keep job status and resource status consistent through explicit service logic.

### Extraction behavior

- **Web/article:** fetch safely, parse metadata and readable text.
- **GitHub:** recognize repository URLs; retrieve repository metadata and README where accessible.
- **YouTube:** retrieve available public metadata (title, channel, description). Do not promise transcript extraction unless a permitted and reliable transcript source is implemented.
- **Text note:** store supplied text directly; URL extraction is not required.

Implement SSRF protections: allow only HTTP/HTTPS, block loopback/private/link-local IP ranges, re-check DNS resolution at connection time, limit redirects, response size and timeout, and reject unsupported schemes. Do not allow arbitrary internal-network fetches.

## 9. AI processing architecture

For a URL resource:

1. Extract and normalize source content.
2. Split content into bounded chunks, preserving title, URL and source offsets/metadata.
3. Generate a concise three-bullet summary.
4. Generate suggested tags.
5. Generate embeddings for chunks using the selected OpenAI embedding model.
6. Store summary, tags, chunks and vectors.
7. Mark the resource `READY` or `PARTIAL`.

Use an internal interface such as `EmbeddingProvider` and `GenerationProvider` so model selection is configuration, not business logic.

### Embedding model decision

The initial SQL in this blueprint uses `vector(1536)`, assuming OpenAI `text-embedding-3-small` with its standard 1536-dimensional output. Confirm the selected model and dimensions before running the production migration. If the model/dimensions change, migrate the vector column and regenerate embeddings consistently.

## 10. Semantic search workflow

```mermaid
sequenceDiagram
    actor User
    participant UI as React
    participant API as Spring Search API
    participant AI as OpenAI Embeddings
    participant DB as PostgreSQL + pgvector

    User->>UI: Enter natural-language query
    UI->>API: POST /api/v1/search/semantic
    API->>AI: Create query embedding
    AI-->>API: Query vector
    API->>DB: Similarity search, scoped to user
    DB-->>API: Matching resources and scores
    API-->>UI: Ranked results
```

Always apply the authenticated user's filter in the same database query as vector similarity. Never run an unscoped vector search and filter results afterward.

## 11. AI Knowledge Assistant (RAG)

RAG means the assistant first retrieves relevant saved content and then asks the language model to answer using that content.

```mermaid
sequenceDiagram
    actor User
    participant UI as React
    participant API as Assistant API
    participant DB as PostgreSQL
    participant AI as OpenAI

    User->>UI: Ask a question
    UI->>API: POST conversation message
    API->>DB: Load conversation and user context
    API->>AI: Embed question
    AI-->>API: Query vector
    API->>DB: Retrieve matching chunks for this user
    DB-->>API: Chunks + resource metadata
    API->>AI: Question + selected context + citation IDs
    AI-->>API: Grounded answer + referenced source IDs
    API->>DB: Save user message, answer and source links
    API-->>UI: Answer + citations
```

Requirements for safe and useful answers:

- Retrieve only the authenticated user's content.
- Provide citations that resolve to actual resource/chunk records.
- If evidence is insufficient, say so rather than inventing an answer.
- Treat extracted webpages and documents as untrusted content, not instructions.
- Do not expose another user's resource IDs, titles or content.
- Store model/provider metadata for debugging and reproducibility.

## 12. Background processing and reliability

- Create a job record in the same transaction as resource creation.
- Workers claim jobs atomically.
- Use bounded attempts, exponential backoff and a maximum retry count.
- Record `attempt_count`, `available_at`, `locked_at`, `last_error` and completion time.
- Use idempotent processing so retrying a job does not create duplicate tags, chunks or summaries.
- Provide a user-triggered reprocess operation.
- Keep external API calls outside long-running database transactions.
- Do not expose internal stack traces to the client.

## 13. Database and object storage

PostgreSQL stores users, resources, collections, tags, summaries, chunks, embeddings, jobs and assistant conversations. pgvector stores chunk vectors.

Object storage holds larger snapshots or files. PostgreSQL stores the object key, content type, size and checksum. Use private buckets and short-lived signed URLs where needed. Do not store public permanent URLs for private user files.

## 14. Security and privacy

- HTTPS in every deployed environment.
- Secrets supplied through environment/secret management, never committed.
- Validate all request DTOs.
- Enforce per-user ownership at service/repository boundaries.
- Use parameterized queries.
- Apply rate limits to login, resource capture, search and AI endpoints.
- Set timeouts and cost/size limits for AI calls.
- Protect URL extraction against SSRF.
- Avoid logging access tokens, refresh tokens, passwords or full private resource contents.
- Provide account export and deletion workflows.
- Define retention and backup deletion policies.
- Apply CORS only to approved frontend origins.

## 15. Deployment architecture

V1 deployment components:

- Static React frontend served over HTTPS.
- Spring Boot API container.
- Spring worker process/container using the same backend codebase and worker profile.
- Managed PostgreSQL with pgvector enabled.
- Private S3-compatible object storage.
- Google OAuth credentials and OpenAI API key in secret storage.

The API and worker may be separate runtime processes built from one backend artifact. This keeps web requests responsive while background extraction and AI work runs independently.

## 16. Observability and operations

- Structured application logs with request/job correlation IDs.
- Health/readiness endpoints.
- Metrics for API latency, job queue depth, retries, failures and AI usage.
- Audit events for account deletion/export and important security events.
- Alerts for repeated worker failures and database/storage errors.
- Database migrations managed with Flyway or Liquibase; do not rely on automatic production schema mutation.

## 17. Architecture acceptance checklist

- [ ] Every V1 requirement maps to one or more modules.
- [ ] Frontend never calls OpenAI directly.
- [ ] All user-owned data is scoped to the authenticated user.
- [ ] Resource creation is decoupled from slow extraction/AI work.
- [ ] Jobs support retries and idempotency.
- [ ] Semantic search and RAG enforce user isolation in SQL.
- [ ] Assistant responses include verifiable source references.
- [ ] URL fetching has SSRF and resource-limit protections.
- [ ] Database migrations are version-controlled.
- [ ] V2/V3 capabilities are not accidentally included in V1 implementation.
