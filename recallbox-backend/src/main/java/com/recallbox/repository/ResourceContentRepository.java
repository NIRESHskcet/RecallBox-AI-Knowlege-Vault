package com.recallbox.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Reads/writes resources.extracted_content (kept out of the JPA entity so list queries stay light). */
@Repository
public class ResourceContentRepository {

    private final JdbcTemplate jdbc;

    public ResourceContentRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<String> find(UUID resourceId) {
        List<String> rows = jdbc.query("select extracted_content from resources where id = ?",
                (rs, i) -> rs.getString(1), resourceId);
        if (rows.isEmpty()) return Optional.empty();
        return Optional.ofNullable(rows.get(0));
    }

    public void save(UUID resourceId, String content, String contentHash) {
        jdbc.update("update resources set extracted_content = ?, content_hash = ?, updated_at = now() where id = ?",
                content, contentHash, resourceId);
    }
}
