package com.recallbox.controller;

import com.recallbox.dto.OtherDtos.AddTagRequest;
import com.recallbox.dto.ResourceDtos.TagDto;
import com.recallbox.security.CurrentUser;
import com.recallbox.service.TagService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@io.swagger.v3.oas.annotations.tags.Tag(name = "Tags")
public class TagController {

    private final TagService service;

    public TagController(TagService service) { this.service = service; }

    @Operation(summary = "List the user's tags")
    @GetMapping("/api/v1/tags")
    public List<TagDto> list() { return service.list(CurrentUser.id()); }

    @Operation(summary = "Add a manual tag to a resource")
    @PostMapping("/api/v1/resources/{id}/tags")
    @ResponseStatus(HttpStatus.CREATED)
    public TagDto add(@PathVariable UUID id, @Valid @RequestBody AddTagRequest body) {
        return service.addManual(CurrentUser.id(), id, body.name());
    }

    @Operation(summary = "Remove a tag from a resource")
    @DeleteMapping("/api/v1/resources/{id}/tags/{tagId}")
    public ResponseEntity<Void> remove(@PathVariable UUID id, @PathVariable UUID tagId) {
        service.removeFromResource(CurrentUser.id(), id, tagId);
        return ResponseEntity.noContent().build();
    }
}
