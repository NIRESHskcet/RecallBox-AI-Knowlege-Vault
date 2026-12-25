package com.recallbox.config;

import com.recallbox.ai.EmbeddingProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Runs after Flyway: logs the real server and pgvector versions and fails fast on incompatibilities
 * (missing pgvector, unsupported server version, or a vector column whose dimension differs from the configured embedding dimension).
 * This is how "PostgreSQL 19 + pgvector 0.8.7" is verified against the actual server rather than assumed.
 */
@Component
public class DatabaseVerifier implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseVerifier.class);

    private final JdbcTemplate jdbc;
    private final AppProperties props;
    private final EmbeddingProvider embeddings;

    public DatabaseVerifier(JdbcTemplate jdbc, AppProperties props, EmbeddingProvider embeddings) {
        this.jdbc = jdbc;
        this.props = props;
        this.embeddings = embeddings;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.getDatabase().isVerifyOnStartup()) {
            log.info("Database verification skipped (recallbox.database.verify-on-startup=false)");
            return;
        }
        String version = jdbc.queryForObject("select version()", String.class);
        Integer versionNum = jdbc.queryForObject("select current_setting('server_version_num')::int", Integer.class);
        log.info("PostgreSQL server: {} (server_version_num={})", version, versionNum);
        if (versionNum != null && versionNum < props.getDatabase().getExpectedMinServerVersionNum()) {
            throw new IllegalStateException("PostgreSQL server_version_num " + versionNum + " is below the supported minimum "
                    + props.getDatabase().getExpectedMinServerVersionNum());
        }
        if (versionNum != null && versionNum < 190000) {
            log.warn("The target server is PostgreSQL 19 but this server reports {}. Running on an older release is supported for development.", versionNum);
        }

        String vector = jdbc.query("select extversion from pg_extension where extname = 'vector'",
                rs -> rs.next() ? rs.getString(1) : null);
        if (vector == null) {
            throw new IllegalStateException("The pgvector extension is not installed in this database. Run: CREATE EXTENSION vector;");
        }
        log.info("pgvector extension version: {}", vector);
        if (!"0.8.7".equals(vector)) {
            log.warn("pgvector {} is installed; the project was written against 0.8.7. Versions >= 0.5 (hnsw) are expected to work.", vector);
        }

        Integer typmod = jdbc.query(
                "select a.atttypmod from pg_attribute a join pg_class c on c.oid = a.attrelid "
                        + "where c.relname = 'embeddings' and a.attname = 'embedding' and not a.attisdropped "
                        + "and c.relnamespace = (select oid from pg_namespace where nspname = current_schema())",
                rs -> rs.next() ? rs.getInt(1) : null);
        int configured = embeddings.dimensions();
        if (typmod == null) {
            throw new IllegalStateException("embeddings.embedding column not found; has the Flyway migration run?");
        }
        if (typmod == -1) {
            if (configured <= 0) {
                throw new IllegalStateException("Configured embedding dimension must be positive, got " + configured);
            }
            log.info("Vector dimension check passed: flexible vector column (active model={} dimensions={})",
                    embeddings.modelName(), configured);
        } else if (typmod != configured) {
            throw new IllegalStateException("embeddings.embedding is vector(" + typmod + ") but active embedding provider ("
                    + embeddings.modelName() + ") is configured for " + configured
                    + " dimensions. Change the configuration or add a migration and re-embed.");
        } else {
            log.info("Vector dimension check passed: vector({})", typmod);
        }
    }
}
