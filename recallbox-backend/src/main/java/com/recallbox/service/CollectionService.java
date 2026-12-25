package com.recallbox.service;

import com.recallbox.dto.OtherDtos.CollectionResponse;
import com.recallbox.dto.OtherDtos.CreateCollectionRequest;
import com.recallbox.dto.OtherDtos.UpdateCollectionRequest;
import com.recallbox.entity.Resource;
import com.recallbox.entity.UserCollection;
import com.recallbox.exception.ApiException;
import com.recallbox.repository.CollectionRepository;
import com.recallbox.repository.ResourceRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CollectionService {

    private final CollectionRepository collections;
    private final ResourceRepository resources;

    public CollectionService(CollectionRepository collections, ResourceRepository resources) {
        this.collections = collections;
        this.resources = resources;
    }

    /** Not paginated on purpose: the frontend loads the whole list (see CONTRACT-DECISIONS D-API-9). */
    @Transactional(readOnly = true)
    public List<CollectionResponse> list(UUID userId) {
        List<UserCollection> all = collections.findByUserIdOrderByCreatedAtDesc(userId);
        if (all.isEmpty()) return List.of();
        Map<UUID, Long> counts = new HashMap<>();
        for (CollectionRepository.CollectionCount c : collections.countResources(all.stream().map(UserCollection::getId).toList())) {
            counts.put(c.getId(), c.getCnt());
        }
        return all.stream().map(c -> toResponse(c, counts.getOrDefault(c.getId(), 0L))).toList();
    }

    @Transactional(readOnly = true)
    public CollectionResponse get(UUID userId, UUID id) {
        UserCollection c = owned(userId, id);
        return toResponse(c, count(c.getId()));
    }

    @Transactional
    public CollectionResponse create(UUID userId, CreateCollectionRequest req) {
        String name = req.name().trim();
        if (name.isEmpty()) throw ApiException.invalidField("name", "Name is required.");
        if (collections.existsByUserIdAndNameIgnoreCase(userId, name)) throw ApiException.conflict("A collection with this name already exists.");
        UserCollection c = new UserCollection();
        c.setUserId(userId);
        c.setName(name);
        c.setDescription(blankToNull(req.description()));
        collections.saveAndFlush(c);
        return toResponse(c, 0);
    }

    @Transactional
    public CollectionResponse update(UUID userId, UUID id, UpdateCollectionRequest req) {
        UserCollection c = owned(userId, id);
        if (req.name() != null) {
            String name = req.name().trim();
            if (name.isEmpty()) throw ApiException.invalidField("name", "Name cannot be blank.");
            collections.findByUserIdAndNameIgnoreCase(userId, name).ifPresent(other -> {
                if (!other.getId().equals(id)) throw ApiException.conflict("A collection with this name already exists.");
            });
            c.setName(name);
        }
        if (req.description() != null) c.setDescription(blankToNull(req.description()));
        collections.saveAndFlush(c);
        return toResponse(c, count(id));
    }

    /** Deleting a collection never deletes its resources (join rows cascade in the database). */
    @Transactional
    public void delete(UUID userId, UUID id) {
        collections.delete(owned(userId, id));
    }

    @Transactional
    public void addResource(UUID userId, UUID collectionId, UUID resourceId) {
        UserCollection c = owned(userId, collectionId);
        Resource r = resource(userId, resourceId);
        r.getCollections().add(c);
        resources.save(r);
    }

    @Transactional
    public void removeResource(UUID userId, UUID collectionId, UUID resourceId) {
        owned(userId, collectionId);
        Resource r = resource(userId, resourceId);
        r.getCollections().removeIf(x -> x.getId().equals(collectionId));
        resources.save(r);
    }

    private UserCollection owned(UUID userId, UUID id) {
        return collections.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Collection"));
    }

    private Resource resource(UUID userId, UUID id) {
        return resources.findByIdAndUserIdAndDeletedAtIsNull(id, userId).orElseThrow(() -> ApiException.notFound("Resource"));
    }

    private long count(UUID id) {
        return collections.countResources(List.of(id)).stream().mapToLong(CollectionRepository.CollectionCount::getCnt).sum();
    }

    private static CollectionResponse toResponse(UserCollection c, long count) {
        return new CollectionResponse(c.getId(), c.getName(), c.getDescription(), count, c.getCreatedAt(), c.getUpdatedAt());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
