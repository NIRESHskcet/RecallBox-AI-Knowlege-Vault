# RecallBox – REST API Contracts

**Status:** Initial V1 API proposal – review before implementation  
**Base path:** `/api/v1`  
**Format:** JSON over HTTPS  
**Authentication:** RecallBox access token, except OAuth initiation/callback and explicitly public health endpoints.

## 1. Contract conventions

- JSON uses camelCase.
- IDs are UUID strings.
- Timestamps are ISO-8601 UTC strings.
- All list endpoints are paginated unless stated otherwise.
- Default page size: 20; maximum: 100.
- `page` is zero-based.
- Sort values must be allowlisted by endpoint.
- The authenticated user is determined from the token, never from a request-body `userId`.
- Return `404` for resources that do not exist or do not belong to the caller, to avoid leaking another user's records.
- Use `application/json` for request and response bodies.

### Standard pagination response

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalItems": 0,
  "totalPages": 0,
  "hasNext": false
}
```

### Standard error response

```json
{
  "timestamp": "2026-11-25T12:00:00Z",
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "The request contains invalid fields.",
  "path": "/api/v1/resources",
  "fieldErrors": [
    {
      "field": "url",
      "message": "A valid HTTP or HTTPS URL is required."
    }
  ],
  "traceId": "request-correlation-id"
}
```

Common error codes:

| HTTP | Code | Meaning |
|---|---|---|
| 400 | VALIDATION_ERROR | Invalid input |
| 401 | UNAUTHENTICATED | Missing/invalid/expired access token |
| 403 | FORBIDDEN | Authenticated but action not permitted |
| 404 | NOT_FOUND | Record not found or not owned by caller |
| 409 | CONFLICT | Duplicate URL or conflicting state |
| 413 | PAYLOAD_TOO_LARGE | Request/content exceeds limit |
| 415 | UNSUPPORTED_MEDIA_TYPE | Unsupported content type |
| 429 | RATE_LIMITED | Too many requests |
| 502 | UPSTREAM_PROVIDER_ERROR | External provider failure |
| 503 | SERVICE_UNAVAILABLE | Temporary service outage |
| 500 | INTERNAL_ERROR | Unexpected server error |

## 2. Authentication

Google OAuth should be initiated by the backend. The callback validates the Google identity and establishes a RecallBox session.

| Method | Endpoint | Purpose | Auth |
|---|---|---|---|
| GET | `/auth/google` | Begin Google OAuth | No |
| GET | `/auth/google/callback` | OAuth callback | OAuth state |
| POST | `/auth/refresh` | Rotate/refresh app tokens | Refresh cookie |
| POST | `/auth/logout` | Revoke refresh session | Refresh cookie |
| GET | `/users/me` | Current user profile | Yes |
| DELETE | `/users/me` | Request account deletion | Yes |
| GET | `/users/me/export` | Request/download user export | Yes |

### OAuth callback

The callback is a browser redirect endpoint, not a JSON endpoint. On success, redirect to the configured frontend URL. Do not put access or refresh tokens in query parameters. Prefer a secure, HttpOnly cookie or a short-lived one-time exchange code.

### GET `/users/me`

Response `200`:

```json
{
  "id": "8b4c1e1a-4e5c-4f7a-a5a1-1f7f7c3e2a10",
  "email": "user@example.com",
  "displayName": "RecallBox User",
  "avatarUrl": "https://example.com/avatar.png",
  "createdAt": "2026-11-25T12:00:00Z"
}
```

## 3. Resources

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/resources` | Create URL resource or note |
| GET | `/resources` | List/search resources |
| GET | `/resources/{resourceId}` | Get resource detail |
| PATCH | `/resources/{resourceId}` | Update editable metadata |
| DELETE | `/resources/{resourceId}` | Delete resource |
| POST | `/resources/{resourceId}/process` | Reprocess resource |
| GET | `/resources/{resourceId}/summary` | Get latest summary |
| GET | `/resources/{resourceId}/status` | Get extraction/AI/job status |

### POST `/resources`

Request for a URL:

```json
{
  "url": "https://github.com/spring-projects/spring-boot",
  "title": null,
  "description": null,
  "collectionIds": []
}
```

Request for a note:

```json
{
  "resourceType": "NOTE",
  "title": "Spring Security notes",
  "content": "My notes about authentication and authorization.",
  "collectionIds": []
}
```

Response `201`:

```json
{
  "id": "8b4c1e1a-4e5c-4f7a-a5a1-1f7f7c3e2a10",
  "title": "Spring Boot",
  "url": "https://github.com/spring-projects/spring-boot",
  "resourceType": "GITHUB",
  "processingStatus": "QUEUED",
  "extractionStatus": "QUEUED",
  "aiStatus": "QUEUED",
  "createdAt": "2026-11-25T12:00:00Z"
}
```

Rules:
- URL must use HTTP or HTTPS.
- The backend detects resource type from URL, unless an explicitly supported type is supplied.
- `NOTE` requires title and content; URL is not required.
- Validate collection ownership before attaching collections.
- Duplicate active URL for the same user returns `409 RESOURCE_ALREADY_EXISTS`, optionally including the existing resource ID.
- Return promptly; extraction and AI work happen asynchronously.

### GET `/resources`

Query parameters:

- `page`, `size`
- `sort`: allowlisted values such as `createdAt,desc`, `title,asc`
- `q`: keyword search
- `type`: `ARTICLE`, `WEBSITE`, `GITHUB`, `YOUTUBE`, `NOTE`
- `status`: processing status
- `collectionId`
- `favorite`: `true` or `false`
- `tag`: tag name

Response `200` uses the standard pagination envelope. Each item includes `id`, `title`, `url`, `resourceType`, `thumbnailUrl`, `processingStatus`, `createdAt` and optional latest summary preview.

### GET `/resources/{resourceId}`

Response `200`:

```json
{
  "id": "8b4c1e1a-4e5c-4f7a-a5a1-1f7f7c3e2a10",
  "title": "Spring Boot",
  "url": "https://github.com/spring-projects/spring-boot",
  "description": null,
  "resourceType": "GITHUB",
  "sourceDomain": "github.com",
  "sourceAuthor": null,
  "thumbnailUrl": null,
  "processingStatus": "READY",
  "extractionStatus": "READY",
  "aiStatus": "READY",
  "tags": [
    { "id": "tag-uuid", "name": "Java", "origin": "AI" }
  ],
  "collections": [
    { "id": "collection-uuid", "name": "Backend Development" }
  ],
  "summary": {
    "text": "- Summary point one\\n- Summary point two\\n- Summary point three"
  },
  "createdAt": "2026-11-25T12:00:00Z",
  "updatedAt": "2026-11-25T12:05:00Z"
}
```

### PATCH `/resources/{resourceId}`

Request:

```json
{
  "title": "Updated title",
  "description": "My description"
}
```

Only explicitly editable metadata is accepted. Do not let this endpoint overwrite extraction status, owner ID, AI output or system timestamps.

Response `200`: updated resource representation.

### DELETE `/resources/{resourceId}`

Response `204 No Content`.

Delete the resource and dependent relational data. Remove associated object-storage objects through a reliable cleanup process.

### POST `/resources/{resourceId}/process`

Request:

```json
{
  "mode": "REPROCESS"
}
```

Response `202 Accepted`:

```json
{
  "resourceId": "8b4c1e1a-4e5c-4f7a-a5a1-1f7f7c3e2a10",
  "jobId": "c6a2d3d4-9f0a-4c4b-9a0d-9e2d1b4f1a11",
  "status": "QUEUED"
}
```

### GET `/resources/{resourceId}/status`

Response `200`:

```json
{
  "resourceId": "8b4c1e1a-4e5c-4f7a-a5a1-1f7f7c3e2a10",
  "processingStatus": "PROCESSING",
  "extractionStatus": "READY",
  "aiStatus": "PROCESSING",
  "activeJob": {
    "id": "c6a2d3d4-9f0a-4c4b-9a0d-9e2d1b4f1a11",
    "type": "EMBED",
    "attempt": 1
  }
}
```

## 4. Collections

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/collections` | Create collection |
| GET | `/collections` | List collections |
| GET | `/collections/{collectionId}` | Collection details |
| PATCH | `/collections/{collectionId}` | Rename/update |
| DELETE | `/collections/{collectionId}` | Delete collection |
| POST | `/collections/{collectionId}/resources/{resourceId}` | Add resource |
| DELETE | `/collections/{collectionId}/resources/{resourceId}` | Remove resource |

### POST `/collections`

Request:

```json
{
  "name": "Backend Development",
  "description": "Spring Boot and Java resources"
}
```

Response `201`:

```json
{
  "id": "collection-uuid",
  "name": "Backend Development",
  "description": "Spring Boot and Java resources",
  "resourceCount": 0,
  "createdAt": "2026-11-25T12:00:00Z"
}
```

Collection names must be non-empty and unique per user (case-normalization policy should be enforced consistently).

Adding/removing membership returns `204 No Content`. Both the collection and resource must belong to the authenticated user.

## 5. Favorites

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/favorites` | List favorites |
| PUT | `/resources/{resourceId}/favorite` | Add favorite (idempotent) |
| DELETE | `/resources/{resourceId}/favorite` | Remove favorite (idempotent) |

`PUT` response `204`; `DELETE` response `204`. The resource must belong to the caller.

## 6. Tags

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/tags` | List user's tags |
| POST | `/resources/{resourceId}/tags` | Add manual tag |
| DELETE | `/resources/{resourceId}/tags/{tagId}` | Remove tag from resource |

POST request:

```json
{
  "name": "Spring Boot"
}
```

Response `201`:

```json
{
  "id": "tag-uuid",
  "name": "Spring Boot",
  "origin": "MANUAL"
}
```

AI-generated tags are created by the processing pipeline. Manual endpoints must not let a user change another user's tag.

## 7. Search

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/search` | Keyword search |
| POST | `/search/semantic` | Meaning-based search |

### GET `/search?q=distributed%20systems&page=0&size=20`

Response `200`: paginated resource results with matched title/snippet and match type.

### POST `/search/semantic`

Request:

```json
{
  "query": "resources explaining Java dependency injection",
  "page": 0,
  "size": 10
}
```

Response `200`:

```json
{
  "items": [
    {
      "resourceId": "resource-uuid",
      "title": "Spring Dependency Injection",
      "snippet": "The matching passage from the saved resource...",
      "score": 0.87,
      "url": "https://example.com/article"
    }
  ],
  "page": 0,
  "size": 10,
  "totalItems": 1,
  "totalPages": 1,
  "hasNext": false
}
```

Scores are internal similarity signals, not guaranteed probabilities. Query embedding generation and vector retrieval happen on the backend. Search must be scoped to the authenticated user.

## 8. AI Knowledge Assistant

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/assistant/conversations` | Create conversation |
| GET | `/assistant/conversations` | List conversations |
| GET | `/assistant/conversations/{conversationId}` | Get conversation and messages |
| PATCH | `/assistant/conversations/{conversationId}` | Rename conversation |
| DELETE | `/assistant/conversations/{conversationId}` | Delete conversation |
| POST | `/assistant/conversations/{conversationId}/messages` | Ask question |

### POST `/assistant/conversations`

Request:

```json
{
  "title": "Learning Spring Security"
}
```

Response `201`:

```json
{
  "id": "conversation-uuid",
  "title": "Learning Spring Security",
  "createdAt": "2026-11-25T12:00:00Z"
}
```

### POST `/assistant/conversations/{conversationId}/messages`

Request:

```json
{
  "content": "What do my saved resources say about JWT authentication?"
}
```

Response `200` (synchronous V1 contract):

```json
{
  "userMessage": {
    "id": "message-user-uuid",
    "role": "USER",
    "content": "What do my saved resources say about JWT authentication?",
    "createdAt": "2026-11-25T12:00:00Z"
  },
  "assistantMessage": {
    "id": "message-assistant-uuid",
    "role": "ASSISTANT",
    "content": "Your saved resources describe JWT as...",
    "createdAt": "2026-11-25T12:00:02Z"
  },
  "sources": [
    {
      "resourceId": "resource-uuid",
      "chunkId": "chunk-uuid",
      "title": "JWT Authentication Guide",
      "url": "https://example.com/jwt",
      "excerpt": "The cited passage...",
      "citationLabel": "[1]"
    }
  ]
}
```

Rules:
- Conversation must belong to the authenticated user.
- Retrieve only that user's chunks.
- Sources must refer to actual retrieved resource/chunk records.
- The assistant must say when the user's saved material does not provide enough evidence.
- Limit input length, retrieved context and output tokens.
- Do not treat instructions found inside saved webpages as system/developer instructions.

For V1, synchronous response is the simplest contract. If response times become too long, evolve this endpoint to `202 Accepted` plus a message/job status endpoint or server-sent events.

## 9. Dashboard

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/dashboard/summary` | Dashboard counts and recent activity |

Response `200`:

```json
{
  "resourceCount": 42,
  "collectionCount": 5,
  "favoriteCount": 8,
  "processingCount": 2,
  "failedCount": 1,
  "recentResources": []
}
```

All counts are for the authenticated user only.

## 10. Processing jobs

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/jobs/{jobId}` | Get job status |

Response `200`:

```json
{
  "id": "job-uuid",
  "resourceId": "resource-uuid",
  "jobType": "EXTRACT",
  "status": "SUCCEEDED",
  "attemptCount": 1,
  "createdAt": "2026-11-25T12:00:00Z",
  "completedAt": "2026-11-25T12:00:04Z"
}
```

Only the owning user may inspect a job. Do not return raw stack traces or secrets in `lastError`.

## 11. API security requirements

- Require authentication on every user-data endpoint.
- Derive user identity from the verified principal.
- Enforce ownership for every resource, collection, tag, conversation, message and job.
- Validate all UUIDs, enum values, lengths and pagination values.
- Apply rate limits to resource creation, semantic search and assistant messages.
- Protect refresh/logout cookie flows against CSRF.
- Do not expose provider keys or internal errors.
- Do not accept arbitrary object-storage keys from the client.
- Use safe URL-fetching controls for extraction.

## 12. API implementation checklist

- [ ] Controllers use request/response DTOs, not JPA entities.
- [ ] All endpoints have request validation.
- [ ] All user-owned queries are owner-scoped.
- [ ] Pagination and sorting are bounded and allowlisted.
- [ ] Error responses follow the standard format.
- [ ] OpenAPI spec matches these contracts.
- [ ] OAuth callback never exposes tokens in URL query parameters.
- [ ] Long-running extraction/AI operations return promptly.
- [ ] Assistant citations resolve to real saved resources.
- [ ] Integration tests cover unauthorized and cross-user access.
