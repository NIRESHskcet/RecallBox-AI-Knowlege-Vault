package com.recallbox.service;

import com.recallbox.dto.ResourceDtos.CollectionRefDto;
import com.recallbox.dto.ResourceDtos.ResourceResponse;
import com.recallbox.dto.ResourceDtos.SummaryDto;
import com.recallbox.dto.ResourceDtos.TagDto;
import com.recallbox.entity.Resource;
import com.recallbox.entity.ResourceSummary;
import com.recallbox.repository.SummaryRepository;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Entity -> DTO. Must be called inside a transaction (lazy tag/collection sets). Summaries are fetched in one query per page. */
@Component
public class ResourceAssembler {

    private final SummaryRepository summaries;

    public ResourceAssembler(SummaryRepository summaries) { this.summaries = summaries; }

    public List<ResourceResponse> toResponses(List<Resource> items) {
        if (items.isEmpty()) return List.of();
        Map<UUID, ResourceSummary> latest = new HashMap<>();
        for (ResourceSummary s : summaries.findLatestForResources(items.stream().map(Resource::getId).toList())) {
            latest.merge(s.getResourceId(), s, (a, b) -> a.getCreatedAt().isAfter(b.getCreatedAt()) ? a : b);
        }
        return items.stream().map(r -> toResponse(r, latest.get(r.getId()))).toList();
    }

    public ResourceResponse toResponse(Resource r) {
        return toResponse(r, summaries.findFirstByResourceIdOrderByCreatedAtDesc(r.getId()).orElse(null));
    }

    private ResourceResponse toResponse(Resource r, ResourceSummary s) {
        List<TagDto> tags = r.getTags().stream().sorted(Comparator.comparing(t -> t.getName().toLowerCase()))
                .map(t -> new TagDto(t.getId(), t.getName(), t.getOrigin())).toList();
        List<CollectionRefDto> cols = r.getCollections().stream().sorted(Comparator.comparing(c -> c.getName().toLowerCase()))
                .map(c -> new CollectionRefDto(c.getId(), c.getName())).toList();
        SummaryDto summary = s == null ? null : new SummaryDto(s.getSummaryText(), s.getCreatedAt());
        return new ResourceResponse(r.getId(), r.getTitle(), r.getUrl(), r.getResourceType(), r.getProcessingStatus(), r.getExtractionStatus(),
                r.getAiStatus(), r.getCreatedAt(), r.getDescription(), r.getSourceDomain(), r.getSourceAuthor(), r.getThumbnailUrl(), tags, cols,
                summary, r.getUpdatedAt(), null, null);
    }
}
