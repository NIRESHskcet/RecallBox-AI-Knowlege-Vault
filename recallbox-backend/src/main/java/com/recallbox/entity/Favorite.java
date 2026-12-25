package com.recallbox.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "favorites")
public class Favorite {

    @EmbeddedId
    private FavoriteId id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Favorite() { }
    public Favorite(UUID userId, UUID resourceId) { this.id = new FavoriteId(userId, resourceId); }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public FavoriteId getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
}
