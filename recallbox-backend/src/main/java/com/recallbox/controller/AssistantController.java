package com.recallbox.controller;

import com.recallbox.dto.OtherDtos.AskRequest;
import com.recallbox.dto.OtherDtos.AskResponse;
import com.recallbox.dto.OtherDtos.AssistantStatusResponse;
import com.recallbox.dto.OtherDtos.ConversationDetailResponse;
import com.recallbox.dto.OtherDtos.ConversationResponse;
import com.recallbox.dto.OtherDtos.CreateConversationRequest;
import com.recallbox.dto.OtherDtos.UpdateConversationRequest;
import com.recallbox.security.CurrentUser;
import com.recallbox.service.AssistantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant")
@Tag(name = "Assistant")
public class AssistantController {

    private final AssistantService service;

    public AssistantController(AssistantService service) { this.service = service; }

    @Operation(summary = "Get active AI provider and reachability status")
    @GetMapping("/status")
    public AssistantStatusResponse status() { return service.status(); }

    @Operation(summary = "List conversations (not paginated)")
    @GetMapping("/conversations")
    public List<ConversationResponse> list() { return service.list(CurrentUser.id()); }

    @Operation(summary = "Create a conversation")
    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse create(@Valid @RequestBody(required = false) CreateConversationRequest body) {
        return service.create(CurrentUser.id(), body == null ? null : body.title());
    }

    @Operation(summary = "Get a conversation with its messages and cited sources")
    @GetMapping("/conversations/{id}")
    public ConversationDetailResponse get(@PathVariable UUID id) { return service.get(CurrentUser.id(), id); }

    @Operation(summary = "Rename a conversation")
    @PatchMapping("/conversations/{id}")
    public ConversationResponse rename(@PathVariable UUID id, @Valid @RequestBody UpdateConversationRequest body) {
        return service.rename(CurrentUser.id(), id, body.title());
    }

    @Operation(summary = "Delete a conversation")
    @DeleteMapping("/conversations/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(CurrentUser.id(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Ask a question grounded in the user's saved resources (synchronous; answer + citations)")
    @PostMapping("/conversations/{id}/messages")
    public AskResponse ask(@PathVariable UUID id, @Valid @RequestBody AskRequest body) {
        return service.ask(CurrentUser.id(), id, body.content());
    }
}
