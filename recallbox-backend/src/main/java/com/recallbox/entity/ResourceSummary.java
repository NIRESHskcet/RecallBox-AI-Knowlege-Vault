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

/** AI summary versions. The newest row by created_at is the current summary. */
@Entity
@Table(name = "resource_summaries")
public class ResourceSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    @Column(name = "summary_text", nullable = false)
    private String summaryText;

    @Column(name = "summary_format", nullable = false, length = 30)
    private String summaryFormat = "THREE_BULLETS";

    @Column(name = "model_name", length = 120)
    private String modelName;

    @Column(name = "prompt_version", length = 50)
    private String promptVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() { if (createdAt == null) createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getResourceId() { return resourceId; }
    public void setResourceId(UUID v) { this.resourceId = v; }
    public String getSummaryText() { return summaryText; }
    public void setSummaryText(String v) { this.summaryText = v; }
    public String getSummaryFormat() { return summaryFormat; }
    public void setSummaryFormat(String v) { this.summaryFormat = v; }
    public String getModelName() { return modelName; }
    public void setModelName(String v) { this.modelName = v; }
    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String v) { this.promptVersion = v; }
    public Instant getCreatedAt() { return createdAt; }
}
