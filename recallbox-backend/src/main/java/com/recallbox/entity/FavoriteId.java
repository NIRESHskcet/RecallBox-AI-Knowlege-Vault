package com.recallbox.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class FavoriteId implements Serializable {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    public FavoriteId() { }
    public FavoriteId(UUID userId, UUID resourceId) { this.userId = userId; this.resourceId = resourceId; }

    public UUID getUserId() { return userId; }
    public UUID getResourceId() { return resourceId; }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FavoriteId other)) return false;
        return Objects.equals(userId, other.userId) && Objects.equals(resourceId, other.resourceId);
    }
    @Override public int hashCode() { return Objects.hash(userId, resourceId); }
}
