package com.recallbox.controller;

import com.recallbox.dto.OtherDtos.SemanticHitResponse;
import com.recallbox.dto.OtherDtos.SemanticSearchRequest;
import com.recallbox.dto.PageResponse;
import com.recallbox.dto.ResourceDtos.ResourceResponse;
import com.recallbox.security.CurrentUser;
import com.recallbox.service.SearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
@Tag(name = "Search")
public class SearchController {

    private final SearchService service;

    public SearchController(SearchService service) { this.service = service; }

    @Operation(summary = "Keyword search (title, description, URL, domain, tags)")
    @GetMapping
    public PageResponse<ResourceResponse> keyword(@RequestParam String q, @RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        return service.keyword(CurrentUser.id(), q, page, size);
    }

    @Operation(summary = "Semantic search over the user's saved knowledge (AI embeddings + pgvector)")
    @PostMapping("/semantic")
    public PageResponse<SemanticHitResponse> semantic(@Valid @RequestBody SemanticSearchRequest body) {
        return service.semantic(CurrentUser.id(), body);
    }
}
