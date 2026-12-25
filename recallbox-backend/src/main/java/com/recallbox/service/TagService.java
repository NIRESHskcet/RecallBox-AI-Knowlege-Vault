package com.recallbox.service;

import com.recallbox.dto.ResourceDtos.TagDto;
import com.recallbox.entity.Resource;
import com.recallbox.entity.Tag;
import com.recallbox.entity.TagOrigin;
import com.recallbox.exception.ApiException;
import com.recallbox.repository.ResourceRepository;
import com.recallbox.repository.TagRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TagService {

    private final TagRepository tags;
    private final ResourceRepository resources;

    public TagService(TagRepository tags, ResourceRepository resources) {
        this.tags = tags;
        this.resources = resources;
    }

    @Transactional(readOnly = true)
    public List<TagDto> list(UUID userId) {
        return tags.findByUserIdOrderByNameAsc(userId).stream().map(TagService::dto).toList();
    }

    /** Reuses an existing tag with the same normalized name (case-insensitive); otherwise creates a MANUAL tag. */
    @Transactional
    public TagDto addManual(UUID userId, UUID resourceId, String rawName) {
        Resource r = resources.findByIdAndUserIdAndDeletedAtIsNull(resourceId, userId).orElseThrow(() -> ApiException.notFound("Resource"));
        String name = TagNames.clean(rawName);
        String normalized = TagNames.normalize(rawName);
        if (normalized.isEmpty()) throw ApiException.invalidField("name", "Name is required.");
        Tag tag = tags.findByUserIdAndNormalizedName(userId, normalized).orElseGet(() -> {
            Tag t = new Tag();
            t.setUserId(userId);
            t.setName(name);
            t.setNormalizedName(normalized);
            t.setOrigin(TagOrigin.MANUAL);
            return tags.save(t);
        });
        r.getTags().add(tag);
        resources.save(r);
        return dto(tag);
    }

    @Transactional
    public void removeFromResource(UUID userId, UUID resourceId, UUID tagId) {
        Resource r = resources.findByIdAndUserIdAndDeletedAtIsNull(resourceId, userId).orElseThrow(() -> ApiException.notFound("Resource"));
        tags.findByIdAndUserId(tagId, userId).orElseThrow(() -> ApiException.notFound("Tag"));
        r.getTags().removeIf(t -> t.getId().equals(tagId));
        resources.save(r);
    }

    private static TagDto dto(Tag t) { return new TagDto(t.getId(), t.getName(), t.getOrigin()); }
}
