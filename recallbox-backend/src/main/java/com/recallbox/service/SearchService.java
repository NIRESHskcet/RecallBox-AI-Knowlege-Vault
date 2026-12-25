package com.recallbox.service;

import com.recallbox.ai.AiProviderException;
import com.recallbox.ai.EmbeddingProvider;
import com.recallbox.config.AppProperties;
import com.recallbox.dto.OtherDtos.SemanticHitResponse;
import com.recallbox.dto.OtherDtos.SemanticSearchRequest;
import com.recallbox.dto.PageResponse;
import com.recallbox.dto.ResourceDtos.ResourceResponse;
import com.recallbox.exception.ApiException;
import com.recallbox.repository.ChunkEmbeddingRepository;
import com.recallbox.repository.ChunkEmbeddingRepository.SearchHit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
public class SearchService {

    private final ResourceService resources;
    private final ChunkEmbeddingRepository chunks;
    private final EmbeddingProvider embeddings;
    private final AppProperties.Search cfg;

    public SearchService(ResourceService resources, ChunkEmbeddingRepository chunks, EmbeddingProvider embeddings, AppProperties props) {
        this.resources = resources;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.cfg = props.getSearch();
    }

    /** Keyword search across title, description, URL, domain and tag names; results carry a snippet and the kind of match. */
    public PageResponse<ResourceResponse> keyword(UUID userId, String q, Integer page, Integer size) {
        if (q == null || q.isBlank()) throw ApiException.invalidField("q", "A search query is required.");
        if (q.length() > 300) throw ApiException.invalidField("q", "Query must be at most 300 characters.");
        Pageable pageable = Paging.of(page, size, null);
        PageResponse<ResourceResponse> result = resources.list(userId, new ResourceSpecifications.Filter(q, null, null, null, null, null), pageable);
        String lq = q.trim().toLowerCase(Locale.ROOT);
        List<ResourceResponse> decorated = result.items().stream().map(r -> r.withSearchInfo(snippet(r), matchType(r, lq))).toList();
        return PageResponse.withItems(result, decorated);
    }

    /** Embeds the query, then ranks the user's chunks by cosine similarity (scoped to the user inside the SQL statement). */
    public PageResponse<SemanticHitResponse> semantic(UUID userId, SemanticSearchRequest req) {
        int page = req.page() == null ? 0 : req.page();
        int size = req.size() == null ? 10 : req.size();
        float[] vector;
        try {
            vector = embeddings.embedQuery(req.query().trim());
        } catch (AiProviderException e) {
            throw AiErrors.toApi(e);
        }
        List<SearchHit> hits = chunks.searchResources(userId, vector, embeddings.modelName(), cfg.getSemanticMinScore(), cfg.getSemanticMaxResults());
        List<SemanticHitResponse> all = hits.stream()
                .map(h -> new SemanticHitResponse(h.resourceId(), h.title(), clip(h.content(), 300), Math.round(h.score() * 1000.0) / 1000.0, h.url())).toList();
        return PageResponse.ofList(all, page, size);
    }

    static String matchType(ResourceResponse r, String lq) {
        if (r.title() != null && r.title().toLowerCase(Locale.ROOT).contains(lq)) return "TITLE";
        if (r.tags() != null && r.tags().stream().anyMatch(t -> t.name().toLowerCase(Locale.ROOT).contains(lq))) return "TAG";
        if (r.description() != null && r.description().toLowerCase(Locale.ROOT).contains(lq)) return "DESCRIPTION";
        if ((r.url() != null && r.url().toLowerCase(Locale.ROOT).contains(lq)) || (r.sourceDomain() != null && r.sourceDomain().toLowerCase(Locale.ROOT).contains(lq))) return "URL";
        return "OTHER";
    }

    static String snippet(ResourceResponse r) {
        if (r.description() != null && !r.description().isBlank()) return clip(r.description(), 200);
        if (r.summary() != null) {
            List<String> bullets = com.recallbox.service.SummaryText.bullets(r.summary().text());
            if (!bullets.isEmpty()) return clip(bullets.get(0), 200);
        }
        return null;
    }

    static String clip(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
