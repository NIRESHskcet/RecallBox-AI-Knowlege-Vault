# RecallBox – PostgreSQL Database Design

**Status:** Initial V1 schema proposal – review before migration  
**Database:** PostgreSQL + pgvector  
**Schema version:** 1.0

## 1. Design principles

1. Every user-owned record is associated with `users.id`.
2. UUID primary keys are used for application entities.
3. Timestamps are stored as `TIMESTAMPTZ` in UTC.
4. Foreign keys enforce relationships.
5. Unique constraints prevent duplicate memberships and favorites.
6. AI-generated content is stored separately from core resource metadata.
7. Extracted text is chunked for semantic retrieval.
8. Vectors are stored in pgvector.
9. Background work is represented by durable job records.
10. The backend derives ownership from the authenticated principal, never from a client-supplied owner ID.

## 2. Entity relationship diagram

```mermaid
erDiagram
    USERS ||--o{ RESOURCES : owns
    USERS ||--o{ COLLECTIONS : creates
    USERS ||--o{ TAGS : owns
    USERS ||--o{ FAVORITES : marks
    USERS ||--o{ PROCESSING_JOBS : requests
    USERS ||--o{ CONVERSATIONS : starts

    RESOURCES ||--o{ RESOURCE_COLLECTIONS : grouped
    COLLECTIONS ||--o{ RESOURCE_COLLECTIONS : contains
    RESOURCES ||--o{ RESOURCE_TAGS : labelled
    TAGS ||--o{ RESOURCE_TAGS : assigned
    RESOURCES ||--o{ RESOURCE_SUMMARIES : summarized
    RESOURCES ||--o{ RESOURCE_CHUNKS : split
    RESOURCE_CHUNKS ||--o{ EMBEDDINGS : represented
    RESOURCES ||--o{ PROCESSING_JOBS : processed
    RESOURCES ||--o{ FAVORITES : favorited
    RESOURCES ||--o{ RESOURCE_SNAPSHOTS : snapshot
    CONVERSATIONS ||--o{ MESSAGES : contains
    MESSAGES ||--o{ MESSAGE_SOURCES : cites
    RESOURCE_CHUNKS ||--o{ MESSAGE_SOURCES : referenced
    RESOURCES ||--o{ MESSAGE_SOURCES : sourced
    USERS ||--o{ REFRESH_TOKENS : has
```

## 3. Tables and responsibilities

| Table | Responsibility |
|---|---|
| users | RecallBox user identity/profile |
| refresh_tokens | Hashed refresh-token records and revocation |
| resources | Saved URLs and text notes |
| collections | User-created folders/collections |
| resource_collections | Many-to-many collection membership |
| tags | Manual and AI-generated tags |
| resource_tags | Many-to-many tag assignment |
| favorites | Favorite resource membership |
| resource_summaries | AI summary versions |
| resource_chunks | Normalized extracted text chunks |
| embeddings | Vector representation for chunks |
| processing_jobs | Durable extraction/AI job queue |
| resource_snapshots | Object-storage snapshot metadata |
| conversations | Assistant conversation threads |
| messages | User and assistant messages |
| message_sources | Citation links from assistant messages to saved content |

## 4. PostgreSQL schema

The SQL below is a proposed initial schema. Run it in a development database first, review it, and manage it through a versioned migration.

```sql
CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    google_subject VARCHAR(255) NOT NULL UNIQUE,
    email VARCHAR(320) NOT NULL,
    display_name VARCHAR(200),
    avatar_url TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT users_email_not_blank CHECK (length(trim(email)) > 0)
);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash TEXT NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id);

CREATE TABLE resources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(500) NOT NULL,
    url TEXT,
    description TEXT,
    resource_type VARCHAR(30) NOT NULL,
    source_domain VARCHAR(255),
    source_author VARCHAR(255),
    thumbnail_url TEXT,
    extracted_content TEXT,
    processing_status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
    extraction_status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
    ai_status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
    content_hash VARCHAR(128),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    CONSTRAINT resources_type_check
        CHECK (resource_type IN ('ARTICLE', 'WEBSITE', 'GITHUB', 'YOUTUBE', 'NOTE')),
    CONSTRAINT resources_processing_status_check
        CHECK (processing_status IN ('QUEUED', 'PROCESSING', 'READY', 'PARTIAL', 'FAILED')),
    CONSTRAINT resources_extraction_status_check
        CHECK (extraction_status IN ('QUEUED', 'PROCESSING', 'READY', 'FAILED', 'SKIPPED')),
    CONSTRAINT resources_ai_status_check
        CHECK (ai_status IN ('QUEUED', 'PROCESSING', 'READY', 'FAILED', 'SKIPPED')),
    CONSTRAINT resources_url_or_note_check
        CHECK (
            (resource_type = 'NOTE' AND (url IS NULL OR length(trim(url)) = 0))
            OR
            (resource_type <> 'NOTE' AND url IS NOT NULL AND length(trim(url)) > 0)
        )
);

CREATE INDEX idx_resources_user_created
    ON resources(user_id, created_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_resources_user_status
    ON resources(user_id, processing_status)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_resources_user_type
    ON resources(user_id, resource_type)
    WHERE deleted_at IS NULL;

-- Exact URL uniqueness per user for active URL resources.
CREATE UNIQUE INDEX uq_resources_user_url_active
    ON resources(user_id, lower(url))
    WHERE url IS NOT NULL AND deleted_at IS NULL;

CREATE TABLE collections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT collections_name_not_blank CHECK (length(trim(name)) > 0),
    CONSTRAINT uq_collections_user_name UNIQUE (user_id, name)
);

CREATE INDEX idx_collections_user_created
    ON collections(user_id, created_at DESC);

CREATE TABLE resource_collections (
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    collection_id UUID NOT NULL REFERENCES collections(id) ON DELETE CASCADE,
    added_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (resource_id, collection_id)
);

CREATE INDEX idx_resource_collections_collection
    ON resource_collections(collection_id, added_at DESC);

CREATE TABLE tags (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(80) NOT NULL,
    normalized_name VARCHAR(80) NOT NULL,
    origin VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT tags_origin_check CHECK (origin IN ('MANUAL', 'AI')),
    CONSTRAINT uq_tags_user_normalized UNIQUE (user_id, normalized_name)
);

CREATE TABLE resource_tags (
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    tag_id UUID NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (resource_id, tag_id)
);

CREATE INDEX idx_resource_tags_tag ON resource_tags(tag_id);

CREATE TABLE favorites (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, resource_id)
);

CREATE INDEX idx_favorites_user_created
    ON favorites(user_id, created_at DESC);

CREATE TABLE resource_summaries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    summary_text TEXT NOT NULL,
    summary_format VARCHAR(30) NOT NULL DEFAULT 'THREE_BULLETS',
    model_name VARCHAR(120),
    prompt_version VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_resource_summaries_resource_created
    ON resource_summaries(resource_id, created_at DESC);

CREATE TABLE resource_chunks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    chunk_index INTEGER NOT NULL,
    content TEXT NOT NULL,
    token_count INTEGER,
    source_start INTEGER,
    source_end INTEGER,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_resource_chunk_index UNIQUE(resource_id, chunk_index),
    CONSTRAINT resource_chunks_index_nonnegative CHECK (chunk_index >= 0)
);

CREATE INDEX idx_resource_chunks_resource
    ON resource_chunks(resource_id, chunk_index);

CREATE TABLE embeddings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chunk_id UUID NOT NULL UNIQUE REFERENCES resource_chunks(id) ON DELETE CASCADE,
    model_name VARCHAR(120) NOT NULL,
    dimensions INTEGER NOT NULL DEFAULT 1536,
    embedding VECTOR(1536) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT embeddings_dimensions_check CHECK (dimensions = 1536)
);

-- Appropriate for cosine-distance retrieval. Confirm index choice after measuring data volume.
CREATE INDEX idx_embeddings_vector_cosine
    ON embeddings USING hnsw (embedding vector_cosine_ops);

CREATE TABLE processing_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    resource_id UUID REFERENCES resources(id) ON DELETE CASCADE,
    job_type VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
    attempt_count INTEGER NOT NULL DEFAULT 0,
    max_attempts INTEGER NOT NULL DEFAULT 4,
    available_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at TIMESTAMPTZ,
    locked_by VARCHAR(150),
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    CONSTRAINT processing_jobs_type_check
        CHECK (job_type IN ('EXTRACT', 'SUMMARIZE', 'TAG', 'EMBED', 'REPROCESS')),
    CONSTRAINT processing_jobs_status_check
        CHECK (status IN ('QUEUED', 'PROCESSING', 'SUCCEEDED', 'FAILED', 'CANCELLED')),
    CONSTRAINT processing_jobs_attempts_check
        CHECK (attempt_count >= 0 AND max_attempts > 0)
);

CREATE INDEX idx_processing_jobs_claim
    ON processing_jobs(status, available_at, created_at)
    WHERE status = 'QUEUED';

CREATE INDEX idx_processing_jobs_user_created
    ON processing_jobs(user_id, created_at DESC);

CREATE TABLE resource_snapshots (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    storage_key TEXT NOT NULL UNIQUE,
    content_type VARCHAR(150),
    size_bytes BIGINT,
    checksum_sha256 VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT snapshot_size_nonnegative CHECK (size_bytes IS NULL OR size_bytes >= 0)
);

CREATE TABLE conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_conversations_user_updated
    ON conversations(user_id, updated_at DESC);

CREATE TABLE messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    model_name VARCHAR(120),
    input_tokens INTEGER,
    output_tokens INTEGER,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT messages_role_check CHECK (role IN ('USER', 'ASSISTANT', 'SYSTEM')),
    CONSTRAINT messages_tokens_nonnegative CHECK (
        (input_tokens IS NULL OR input_tokens >= 0)
        AND (output_tokens IS NULL OR output_tokens >= 0)
    )
);

CREATE INDEX idx_messages_conversation_created
    ON messages(conversation_id, created_at);

CREATE TABLE message_sources (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    message_id UUID NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    resource_id UUID NOT NULL REFERENCES resources(id) ON DELETE CASCADE,
    chunk_id UUID REFERENCES resource_chunks(id) ON DELETE SET NULL,
    citation_label VARCHAR(50),
    excerpt TEXT,
    relevance_score DOUBLE PRECISION,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_message_sources_message
    ON message_sources(message_id);

CREATE INDEX idx_message_sources_resource
    ON message_sources(resource_id);

```

## 5. Important relationship explanations

- `users → resources`: one user owns many resources.
- `resources ↔ collections`: many-to-many, implemented through `resource_collections`.
- `resources ↔ tags`: many-to-many, implemented through `resource_tags`.
- `users ↔ favorites/resources`: a user can favorite many resources; a resource can be favorited by its owner.
- `resources → resource_chunks`: one resource is split into multiple searchable chunks.
- `resource_chunks → embeddings`: each chunk has one embedding in this initial design.
- `conversations → messages`: one conversation contains ordered messages.
- `messages → message_sources`: assistant messages can cite the resource chunks used to produce the answer.

## 6. Important implementation rules

### Ownership checks

Foreign keys alone do not guarantee that a collection and resource belong to the same user. Before inserting into `resource_collections`, `resource_tags` or `favorites`, the service must verify ownership of every referenced record. Consider composite user-scoped foreign keys in a later hardening migration if desired.

### Duplicate URL behavior

The unique index prevents the same normalized lowercase URL from being saved twice by the same user while the original resource is active. URL canonicalization (removing tracking parameters, normalizing host/path, handling trailing slashes) must be defined in backend logic before relying on exact duplicate behavior. Do not remove meaningful query parameters.

### Summary history

`resource_summaries` stores summary versions. The newest row by `created_at` is the current summary unless a later schema adds an explicit active-version pointer.

### Vector dimensions

`VECTOR(1536)` assumes OpenAI `text-embedding-3-small` at 1536 dimensions. Confirm the model and dimensions before production migration. All stored vectors and query vectors must use the same model/dimensions.

### Job claiming

Workers should claim jobs with a short transaction using `FOR UPDATE SKIP LOCKED`, update status to `PROCESSING`, set `locked_at` and `locked_by`, then commit. External extraction and AI calls must not run while holding row locks.

### Account deletion

The `users` foreign keys use cascading deletion for core application data. Object-storage objects require a separate deletion workflow because PostgreSQL cannot cascade into S3. For production, consider a deletion-request state and asynchronous cleanup before permanently removing the user row.

## 7. Decisions to confirm before production

1. Confirm embedding model and vector dimensions.
2. Confirm whether URL duplicate detection is exact or canonicalized.
3. Confirm snapshot retention and object-storage provider.
4. Confirm soft-delete versus immediate deletion behavior.
5. Confirm whether resource content is retained after a source URL becomes unavailable.
6. Confirm maximum resource size and chunking strategy.
7. Confirm whether a note is processed by the same AI pipeline as URL content.
8. Confirm account export format and deletion completion policy.

## 8. Schema validation checklist

- [ ] Run in a disposable PostgreSQL database with pgvector installed.
- [ ] Verify all foreign keys and indexes are created.
- [ ] Test duplicate URL constraint.
- [ ] Test user ownership rules in service logic.
- [ ] Test collection/resource and tag/resource membership.
- [ ] Test vector insert and cosine-distance query.
- [ ] Test job claiming with two workers.
- [ ] Test resource deletion and object-storage cleanup.
- [ ] Add a Flyway migration and test rollback/forward strategy.
