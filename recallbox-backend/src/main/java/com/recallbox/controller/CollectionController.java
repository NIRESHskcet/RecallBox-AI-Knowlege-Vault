package com.recallbox.controller;

import com.recallbox.dto.OtherDtos.CollectionResponse;
import com.recallbox.dto.OtherDtos.CreateCollectionRequest;
import com.recallbox.dto.OtherDtos.UpdateCollectionRequest;
import com.recallbox.security.CurrentUser;
import com.recallbox.service.CollectionService;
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
@RequestMapping("/api/v1/collections")
@Tag(name = "Collections")
public class CollectionController {

    private final CollectionService service;

    public CollectionController(CollectionService service) { this.service = service; }

    @Operation(summary = "List all collections (not paginated)")
    @GetMapping
    public List<CollectionResponse> list() { return service.list(CurrentUser.id()); }

    @Operation(summary = "Create a collection")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionResponse create(@Valid @RequestBody CreateCollectionRequest body) { return service.create(CurrentUser.id(), body); }

    @Operation(summary = "Get a collection")
    @GetMapping("/{id}")
    public CollectionResponse get(@PathVariable UUID id) { return service.get(CurrentUser.id(), id); }

    @Operation(summary = "Rename / update a collection")
    @PatchMapping("/{id}")
    public CollectionResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateCollectionRequest body) {
        return service.update(CurrentUser.id(), id, body);
    }

    @Operation(summary = "Delete a collection (its resources are kept)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(CurrentUser.id(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Add a resource to a collection (idempotent)")
    @PostMapping("/{collectionId}/resources/{resourceId}")
    public ResponseEntity<Void> add(@PathVariable UUID collectionId, @PathVariable UUID resourceId) {
        service.addResource(CurrentUser.id(), collectionId, resourceId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Remove a resource from a collection (idempotent)")
    @DeleteMapping("/{collectionId}/resources/{resourceId}")
    public ResponseEntity<Void> remove(@PathVariable UUID collectionId, @PathVariable UUID resourceId) {
        service.removeResource(CurrentUser.id(), collectionId, resourceId);
        return ResponseEntity.noContent().build();
    }
}
