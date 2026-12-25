package com.recallbox.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Table {@code resources}. The potentially large {@code extracted_content} column is deliberately NOT mapped:
 * it is read/written through ResourceContentRepository so list queries never load document bodies.
 */
@Entity
@Table(name = "resources")
public class Resource {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 500)
    private String title;

    @Column
    private String url;

    @Column
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 30)
    private ResourceType resourceType;

    @Column(name = "source_domain", length = 255)
    private String sourceDomain;

    @Column(name = "source_author", length = 255)
    private String sourceAuthor;

    @Column(name = "thumbnail_url")
    private String thumbnailUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false, length = 20)
    private ProcessingStatus processingStatus = ProcessingStatus.QUEUED;

    @Enumerated(EnumType.STRING)
    @Column(name = "extraction_status", nullable = false, length = 20)
    private StepStatus extractionStatus = StepStatus.QUEUED;

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_status", nullable = false, length = 20)
    private StepStatus aiStatus = StepStatus.QUEUED;

    @Column(name = "content_hash", length = 128)
    private String contentHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @ManyToMany
    @JoinTable(name = "resource_collections",
            joinColumns = @JoinColumn(name = "resource_id"),
            inverseJoinColumns = @JoinColumn(name = "collection_id"))
    private Set<UserCollection> collections = new HashSet<>();

    @ManyToMany
    @JoinTable(name = "resource_tags",
            joinColumns = @JoinColumn(name = "resource_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<Tag> tags = new HashSet<>();

    @PrePersist
    void onCreate() { Instant now = Instant.now(); createdAt = now; updatedAt = now; }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID v) { this.userId = v; }
    public String getTitle() { return title; }
    public void setTitle(String v) { this.title = v; }
    public String getUrl() { return url; }
    public void setUrl(String v) { this.url = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public ResourceType getResourceType() { return resourceType; }
    public void setResourceType(ResourceType v) { this.resourceType = v; }
    public String getSourceDomain() { return sourceDomain; }
    public void setSourceDomain(String v) { this.sourceDomain = v; }
    public String getSourceAuthor() { return sourceAuthor; }
    public void setSourceAuthor(String v) { this.sourceAuthor = v; }
    public String getThumbnailUrl() { return thumbnailUrl; }
    public void setThumbnailUrl(String v) { this.thumbnailUrl = v; }
    public ProcessingStatus getProcessingStatus() { return processingStatus; }
    public void setProcessingStatus(ProcessingStatus v) { this.processingStatus = v; }
    public StepStatus getExtractionStatus() { return extractionStatus; }
    public void setExtractionStatus(StepStatus v) { this.extractionStatus = v; }
    public StepStatus getAiStatus() { return aiStatus; }
    public void setAiStatus(StepStatus v) { this.aiStatus = v; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String v) { this.contentHash = v; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant v) { this.deletedAt = v; }
    public Set<UserCollection> getCollections() { return collections; }
    public Set<Tag> getTags() { return tags; }
}
