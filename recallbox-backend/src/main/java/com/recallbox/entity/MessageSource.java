package com.recallbox.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "message_sources")
public class MessageSource {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    @Column(name = "chunk_id")
    private UUID chunkId;

    @Column(name = "citation_label", length = 50)
    private String citationLabel;

    @Column
    private String excerpt;

    @Column(name = "relevance_score")
    private Double relevanceScore;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getMessageId() { return messageId; }
    public void setMessageId(UUID v) { this.messageId = v; }
    public UUID getResourceId() { return resourceId; }
    public void setResourceId(UUID v) { this.resourceId = v; }
    public UUID getChunkId() { return chunkId; }
    public void setChunkId(UUID v) { this.chunkId = v; }
    public String getCitationLabel() { return citationLabel; }
    public void setCitationLabel(String v) { this.citationLabel = v; }
    public String getExcerpt() { return excerpt; }
    public void setExcerpt(String v) { this.excerpt = v; }
    public Double getRelevanceScore() { return relevanceScore; }
    public void setRelevanceScore(Double v) { this.relevanceScore = v; }
    public Instant getCreatedAt() { return createdAt; }
}
