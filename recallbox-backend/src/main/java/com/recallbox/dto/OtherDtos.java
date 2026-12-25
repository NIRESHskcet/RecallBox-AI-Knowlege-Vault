package com.recallbox.dto;

import com.recallbox.entity.MessageRole;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Collections, tags, search and assistant bodies. */
public final class OtherDtos {

    private OtherDtos() { }

    // ----- collections
    public record CreateCollectionRequest(
            @NotBlank(message = "Name is required") @Size(max = 120, message = "Name must be at most 120 characters") String name,
            @Size(max = 500, message = "Description must be at most 500 characters") String description) { }

    public record UpdateCollectionRequest(
            @Size(max = 120, message = "Name must be at most 120 characters") String name,
            @Size(max = 500, message = "Description must be at most 500 characters") String description) { }

    public record CollectionResponse(UUID id, String name, String description, long resourceCount, Instant createdAt, Instant updatedAt) { }

    // ----- tags
    public record AddTagRequest(@NotBlank(message = "Name is required") @Size(max = 80, message = "Name must be at most 80 characters") String name) { }

    // ----- search
    public record SemanticSearchRequest(
            @NotBlank(message = "Query is required") @Size(max = 1000, message = "Query must be at most 1000 characters") String query,
            @Min(value = 0, message = "page must be >= 0") Integer page,
            @Min(value = 1, message = "size must be >= 1") @Max(value = 50, message = "size must be <= 50") Integer size) { }

    public record SemanticHitResponse(UUID resourceId, String title, String snippet, double score, String url) { }

    // ----- assistant
    public record CreateConversationRequest(@Size(max = 200, message = "Title must be at most 200 characters") String title) { }

    public record UpdateConversationRequest(
            @NotBlank(message = "Title is required") @Size(max = 200, message = "Title must be at most 200 characters") String title) { }

    public record ConversationResponse(UUID id, String title, Instant createdAt, Instant updatedAt) { }

    public record AskRequest(
            @NotBlank(message = "Content is required") @Size(max = 10000, message = "Content must be at most 10000 characters") String content) { }

    public record SourceResponse(UUID resourceId, UUID chunkId, String title, String url, String excerpt, String citationLabel) { }

    public record ChatMessageResponse(UUID id, MessageRole role, String content, Instant createdAt, List<SourceResponse> sources) { }

    public record AskResponse(ChatMessageResponse userMessage, ChatMessageResponse assistantMessage, List<SourceResponse> sources) { }

    public record ConversationDetailResponse(UUID id, String title, Instant createdAt, Instant updatedAt, List<ChatMessageResponse> messages) { }

    public record AssistantStatusResponse(String provider, String chatModel, String embeddingModel, boolean configured, boolean reachable, String message) { }
}
