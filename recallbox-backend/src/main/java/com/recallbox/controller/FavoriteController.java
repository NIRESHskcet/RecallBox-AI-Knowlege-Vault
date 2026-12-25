package com.recallbox.controller;

import com.recallbox.dto.PageResponse;
import com.recallbox.dto.ResourceDtos.ResourceResponse;
import com.recallbox.security.CurrentUser;
import com.recallbox.service.FavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Favorites")
public class FavoriteController {

    private final FavoriteService service;

    public FavoriteController(FavoriteService service) { this.service = service; }

    @Operation(summary = "List favorite resources (most recently favorited first)")
    @GetMapping("/api/v1/favorites")
    public PageResponse<ResourceResponse> list(@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return service.list(CurrentUser.id(), page, size);
    }

    @Operation(summary = "Add to favorites (idempotent)")
    @PutMapping("/api/v1/resources/{id}/favorite")
    public ResponseEntity<Void> add(@PathVariable UUID id) {
        service.add(CurrentUser.id(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Remove from favorites (idempotent)")
    @DeleteMapping("/api/v1/resources/{id}/favorite")
    public ResponseEntity<Void> remove(@PathVariable UUID id) {
        service.remove(CurrentUser.id(), id);
        return ResponseEntity.noContent().build();
    }
}
