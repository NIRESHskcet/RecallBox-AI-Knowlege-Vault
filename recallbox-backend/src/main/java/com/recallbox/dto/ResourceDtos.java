package com.recallbox.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.recallbox.entity.ProcessingStatus;
import com.recallbox.entity.ResourceType;
import com.recallbox.entity.StepStatus;
import com.recallbox.entity.TagOrigin;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Resource-related request/response bodies (camelCase JSON, matching openapi.yaml and rest-api-contracts.md). */
public final class ResourceDtos {

    private ResourceDtos() { }

    public record TagDto(UUID id, String name, TagOrigin origin) { }

    public record CollectionRefDto(UUID id, String name) { }

    public record SummaryDto(String text, Instant createdAt) { }

    /** snippet and matchType are only present on keyword-search results. */
    public record ResourceResponse(
            UUID id,
            String title,
            String url,
            ResourceType resourceType,
            ProcessingStatus processingStatus,
            StepStatus extractionStatus,
            StepStatus aiStatus,
            Instant createdAt,
            String description,
            String sourceDomain,
            String sourceAuthor,
            String thumbnailUrl,
            List<TagDto> tags,
            List<CollectionRefDto> collections,
            SummaryDto summary,
            Instant updatedAt,
            @JsonInclude(JsonInclude.Include.NON_NULL) String snippet,
            @JsonInclude(JsonInclude.Include.NON_NULL) String matchType) {

        public ResourceResponse withSearchInfo(String snippetValue, String matchTypeValue) {
            return new ResourceResponse(id, title, url, resourceType, processingStatus, extractionStatus, aiStatus, createdAt, description,
                    sourceDomain, sourceAuthor, thumbnailUrl, tags, collections, summary, updatedAt, snippetValue, matchTypeValue);
        }
    }

    public record CreateResourceRequest(
            @Size(max = 2048, message = "URL is too long") String url,
            ResourceType resourceType,
            @Size(max = 500, message = "Title must be at most 500 characters") String title,
            @Size(max = 2000, message = "Description must be at most 2000 characters") String description,
            @Size(max = 100000, message = "Content must be at most 100000 characters") String content,
            @Size(max = 50, message = "At most 50 collections") List<UUID> collectionIds) { }

    /** Absent field = unchanged. */
    public record UpdateResourceRequest(
            @Size(max = 500, message = "Title must be at most 500 characters") String title,
            @Size(max = 2000, message = "Description must be at most 2000 characters") String description) { }

    public record ProcessRequest(String mode) { }

    public record QueuedJobResponse(UUID resourceId, UUID jobId, String status) { }

    public record ActiveJobDto(UUID id, String type, int attempt) { }

    public record ResourceStatusResponse(UUID resourceId, ProcessingStatus processingStatus, StepStatus extractionStatus, StepStatus aiStatus,
                                         ActiveJobDto activeJob) { }
}
