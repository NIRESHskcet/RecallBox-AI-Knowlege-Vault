-- V1: initial RecallBox schema.
-- Source: the approved schema.sql (unchanged table/column definitions) with these deliberate differences:
--   * pgcrypto extension dropped: gen_random_uuid() is built into PostgreSQL 13+.
--   * hardening statements appended at the bottom (see CONTRACT-DECISIONS.md D-DB-*).
-- Requires the pgvector extension. If the database user cannot create extensions, run once as a superuser:
--   CREATE EXTENSION IF NOT EXISTS vector;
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

-- ---------------------------------------------------------------------------------------------
-- Hardening additions (not in the original schema.sql)
-- ---------------------------------------------------------------------------------------------

-- Case-insensitive collection names per user (the original UNIQUE(user_id, name) is case-sensitive).
CREATE UNIQUE INDEX uq_collections_user_lower_name ON collections(user_id, lower(name));

-- At most one active (QUEUED/PROCESSING) job per resource and type: makes enqueueing idempotent under concurrency.
CREATE UNIQUE INDEX uq_processing_jobs_active
    ON processing_jobs(resource_id, job_type)
    WHERE status IN ('QUEUED', 'PROCESSING') AND resource_id IS NOT NULL;

-- Embeddings are only comparable within one model: lookups filter on it.
CREATE INDEX idx_embeddings_model ON embeddings(model_name);

-- Stale-lock recovery scan.
CREATE INDEX idx_processing_jobs_processing
    ON processing_jobs(locked_at)
    WHERE status = 'PROCESSING';

-- Account purge scan.
CREATE INDEX idx_users_deleted_at ON users(deleted_at) WHERE deleted_at IS NOT NULL;

-- Refresh-token cleanup scan.
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens(expires_at);
