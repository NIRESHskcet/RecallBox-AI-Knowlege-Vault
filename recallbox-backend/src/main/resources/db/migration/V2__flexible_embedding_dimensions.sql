-- V2: Allow both local Ollama (nomic-embed-text, 768 dims) and cloud Gemini (gemini-embedding-001, 1536 dims)
-- embeddings to coexist in the same table without breaking existing 1536-dim rows.

DROP INDEX IF EXISTS idx_embeddings_vector_cosine;

ALTER TABLE embeddings
    DROP CONSTRAINT IF EXISTS embeddings_dimensions_check;

ALTER TABLE embeddings
    ALTER COLUMN dimensions DROP DEFAULT;

ALTER TABLE embeddings
    ALTER COLUMN embedding TYPE VECTOR USING embedding::vector;

ALTER TABLE embeddings
    ADD CONSTRAINT embeddings_dimensions_check CHECK (dimensions IN (768, 1536));

-- Partial HNSW expression indexes per supported dimension (pgvector requires fixed dims for HNSW indexes).
CREATE INDEX idx_embeddings_vector_cosine_768
    ON embeddings USING hnsw ((embedding::vector(768)) vector_cosine_ops)
    WHERE dimensions = 768;

CREATE INDEX idx_embeddings_vector_cosine_1536
    ON embeddings USING hnsw ((embedding::vector(1536)) vector_cosine_ops)
    WHERE dimensions = 1536;
