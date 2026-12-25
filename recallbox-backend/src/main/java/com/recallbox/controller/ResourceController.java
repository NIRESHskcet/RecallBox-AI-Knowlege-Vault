package com.recallbox.controller;

import com.recallbox.dto.PageResponse;
import com.recallbox.dto.ResourceDtos.CreateResourceRequest;
import com.recallbox.dto.ResourceDtos.ProcessRequest;
import com.recallbox.dto.ResourceDtos.QueuedJobResponse;
import com.recallbox.dto.ResourceDtos.ResourceResponse;
import com.recallbox.dto.ResourceDtos.ResourceStatusResponse;
import com.recallbox.dto.ResourceDtos.SummaryDto;
import com.recallbox.dto.ResourceDtos.UpdateResourceRequest;
import com.recallbox.entity.ProcessingStatus;
import com.recallbox.entity.ResourceType;
import com.recallbox.exception.ApiException;
import com.recallbox.security.CurrentUser;
import com.recallbox.service.Paging;
import com.recallbox.service.ResourceService;
import com.recallbox.service.ResourceSpecifications;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/resources")
@Tag(name = "Resources")
public class ResourceController {

    private final ResourceService service;

    public ResourceController(ResourceService service) { this.service = service; }

    @Operation(summary = "List resources (paginated, filterable)")
    @GetMapping
    public PageResponse<ResourceResponse> list(@RequestParam(required = false) String q,
                                               @RequestParam(required = false) ResourceType type,
                                               @RequestParam(required = false) ProcessingStatus status,
                                               @RequestParam(required = false) UUID collectionId,
                                               @RequestParam(required = false) Boolean favorite,
                                               @RequestParam(required = false) String tag,
                                               @RequestParam(required = false) String sort,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer size) {
        return service.list(CurrentUser.id(), new ResourceSpecifications.Filter(q, type, status, collectionId, favorite, tag), Paging.of(page, size, sort));
    }

    @Operation(summary = "Create a URL resource or text note (extraction and AI run asynchronously)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResourceResponse create(@Valid @RequestBody CreateResourceRequest body) {
        return service.create(CurrentUser.id(), body);
    }

    @Operation(summary = "Get resource detail")
    @GetMapping("/{id}")
    public ResourceResponse get(@PathVariable UUID id) {
        return service.get(CurrentUser.id(), id);
    }

    @Operation(summary = "Update editable metadata (title, description)")
    @PatchMapping("/{id}")
    public ResourceResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateResourceRequest body) {
        return service.update(CurrentUser.id(), id, body);
    }

    @Operation(summary = "Delete a resource and everything derived from it")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(CurrentUser.id(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Queue reprocessing (202; idempotent while work is already queued)")
    @PostMapping("/{id}/process")
    public ResponseEntity<QueuedJobResponse> process(@PathVariable UUID id, @RequestBody(required = false) ProcessRequest body) {
        if (body != null && body.mode() != null && !"REPROCESS".equals(body.mode())) {
            throw ApiException.invalidField("mode", "Only REPROCESS is supported.");
        }
        return ResponseEntity.accepted().body(service.reprocess(CurrentUser.id(), id));
    }

    @Operation(summary = "Get the latest AI summary (404 until one exists)")
    @GetMapping("/{id}/summary")
    public SummaryDto summary(@PathVariable UUID id) {
        return service.summary(CurrentUser.id(), id);
    }

    @Operation(summary = "Get extraction / AI / job status")
    @GetMapping("/{id}/status")
    public ResourceStatusResponse status(@PathVariable UUID id) {
        return service.status(CurrentUser.id(), id);
    }
}
