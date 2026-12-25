package com.recallbox.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * resource_chunks + embeddings access via JDBC. pgvector values are bound as text and cast with CAST(? AS vector),
 * which avoids a Hibernate vector type mapping and works with any pgvector release.
 *
 * Every similarity query filters on user_id IN THE SAME SQL STATEMENT (never filter after the vector search).
 * The queries are exact (sequential distance scan over the user's own rows); at personal-vault scale that is fast and
 * avoids the recall loss ANN indexes suffer when combined with a selective WHERE clause.
 */
@Repository
public class ChunkEmbeddingRepository {

    public record NewChunk(int index, String content, int tokenEstimate, int sourceStart, int sourceEnd) { }

    public record SearchHit(UUID resourceId, UUID chunkId, String title, String url, String content, double score) { }

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public ChunkEmbeddingRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
        this.jdbc = jdbc;
        this.named = named;
    }

    /** Text form pgvector accepts: [0.1,0.2,...]. Rejects non-finite values. */
    public static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10 + 2);
        sb.append('[');
        for (int i = 0; i < v.length; i++) {
            if (!Float.isFinite(v[i])) throw new IllegalArgumentException("Embedding contains a non-finite value at index " + i);
            if (i > 0) sb.append(',');
            sb.append(Float.toString(v[i]));
        }
        return sb.append(']').toString();
    }

    /** Atomically replaces all chunks (and, by cascade, embeddings) of a resource. chunks and vectors must align by index. */
    @Transactional
    public int replaceChunks(UUID resourceId, List<NewChunk> chunks, List<float[]> vectors, String modelName, int dimensions) {
        if (chunks.size() != vectors.size()) {
            throw new IllegalArgumentException("chunks (" + chunks.size() + ") and vectors (" + vectors.size() + ") must have the same size");
        }
        jdbc.update("delete from resource_chunks where resource_id = ?", resourceId);
        for (int i = 0; i < chunks.size(); i++) {
            NewChunk c = chunks.get(i);
            float[] v = vectors.get(i);
            if (v.length != dimensions) {
                throw new IllegalArgumentException("Embedding " + i + " has " + v.length + " dimensions, expected " + dimensions);
            }
            UUID chunkId = UUID.randomUUID();
            jdbc.update("insert into resource_chunks(id, resource_id, chunk_index, content, token_count, source_start, source_end) "
                            + "values (?, ?, ?, ?, ?, ?, ?)",
                    chunkId, resourceId, c.index(), c.content(), c.tokenEstimate(), c.sourceStart(), c.sourceEnd());
            jdbc.update("insert into embeddings(id, chunk_id, model_name, dimensions, embedding) values (?, ?, ?, ?, CAST(? AS vector))",
                    UUID.randomUUID(), chunkId, modelName, dimensions, toVectorLiteral(v));
        }
        return chunks.size();
    }

    @Transactional
    public void deleteChunks(UUID resourceId) {
        jdbc.update("delete from resource_chunks where resource_id = ?", resourceId);
    }

    public int countChunks(UUID resourceId) {
        Integer n = jdbc.queryForObject("select count(*) from resource_chunks where resource_id = ?", Integer.class, resourceId);
        return n == null ? 0 : n;
    }

    /** Best chunk per resource, ranked by cosine similarity, restricted to one user and one embedding model. */
    public List<SearchHit> searchResources(UUID userId, float[] query, String modelName, double minScore, int limit) {
        String sql = "select resource_id, chunk_id, title, url, content, distance from ("
                + " select distinct on (r.id) r.id as resource_id, c.id as chunk_id, r.title as title, r.url as url, c.content as content,"
                + "   (e.embedding <=> CAST(:q AS vector)) as distance"
                + " from embeddings e join resource_chunks c on c.id = e.chunk_id join resources r on r.id = c.resource_id"
                + " where r.user_id = :uid and r.deleted_at is null and e.model_name = :model"
                + " order by r.id, e.embedding <=> CAST(:q AS vector)"
                + ") best where distance <= :maxDistance order by distance limit :limit";
        MapSqlParameterSource p = params(userId, query, modelName, minScore).addValue("limit", limit);
        return named.query(sql, p, (rs, i) -> new SearchHit(
                rs.getObject("resource_id", UUID.class), rs.getObject("chunk_id", UUID.class),
                rs.getString("title"), rs.getString("url"), rs.getString("content"), 1.0 - rs.getDouble("distance")));
    }

    /** Top chunks for RAG, capped per resource so one long document cannot crowd out the rest. */
    public List<SearchHit> searchChunks(UUID userId, float[] query, String modelName, double minScore, int perResource, int limit) {
        String sql = "select resource_id, chunk_id, title, url, content, distance from ("
                + " select r.id as resource_id, c.id as chunk_id, r.title as title, r.url as url, c.content as content,"
                + "   (e.embedding <=> CAST(:q AS vector)) as distance,"
                + "   row_number() over (partition by r.id order by e.embedding <=> CAST(:q AS vector)) as rn"
                + " from embeddings e join resource_chunks c on c.id = e.chunk_id join resources r on r.id = c.resource_id"
                + " where r.user_id = :uid and r.deleted_at is null and e.model_name = :model"
                + ") ranked where rn <= :perResource and distance <= :maxDistance order by distance limit :limit";
        MapSqlParameterSource p = params(userId, query, modelName, minScore).addValue("perResource", perResource).addValue("limit", limit);
        return named.query(sql, p, (rs, i) -> new SearchHit(
                rs.getObject("resource_id", UUID.class), rs.getObject("chunk_id", UUID.class),
                rs.getString("title"), rs.getString("url"), rs.getString("content"), 1.0 - rs.getDouble("distance")));
    }

    private MapSqlParameterSource params(UUID userId, float[] query, String modelName, double minScore) {
        return new MapSqlParameterSource()
                .addValue("q", toVectorLiteral(query))
                .addValue("uid", userId)
                .addValue("model", modelName)
                .addValue("maxDistance", 1.0 - minScore);
    }
}
