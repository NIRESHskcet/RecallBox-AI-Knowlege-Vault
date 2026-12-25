package com.recallbox.service;

import com.recallbox.dto.PageResponse;
import com.recallbox.dto.ResourceDtos.ResourceResponse;
import com.recallbox.entity.Favorite;
import com.recallbox.entity.FavoriteId;
import com.recallbox.entity.Resource;
import com.recallbox.exception.ApiException;
import com.recallbox.repository.FavoriteRepository;
import com.recallbox.repository.ResourceRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FavoriteService {

    private final FavoriteRepository favorites;
    private final ResourceRepository resources;
    private final ResourceAssembler assembler;

    public FavoriteService(FavoriteRepository favorites, ResourceRepository resources, ResourceAssembler assembler) {
        this.favorites = favorites;
        this.resources = resources;
        this.assembler = assembler;
    }

    @Transactional(readOnly = true)
    public PageResponse<ResourceResponse> list(UUID userId, Integer page, Integer size) {
        Page<Resource> p = resources.findFavorites(userId, Paging.unsorted(page, size));
        List<ResourceResponse> items = assembler.toResponses(p.getContent());
        return new PageResponse<>(items, p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages(), p.hasNext());
    }

    /** Idempotent. */
    @Transactional
    public void add(UUID userId, UUID resourceId) {
        ensureOwned(userId, resourceId);
        FavoriteId id = new FavoriteId(userId, resourceId);
        if (!favorites.existsById(id)) favorites.save(new Favorite(userId, resourceId));
    }

    /** Idempotent. */
    @Transactional
    public void remove(UUID userId, UUID resourceId) {
        ensureOwned(userId, resourceId);
        favorites.deleteByUserAndResource(userId, resourceId);
    }

    private void ensureOwned(UUID userId, UUID resourceId) {
        resources.findByIdAndUserIdAndDeletedAtIsNull(resourceId, userId).orElseThrow(() -> ApiException.notFound("Resource"));
    }
}
