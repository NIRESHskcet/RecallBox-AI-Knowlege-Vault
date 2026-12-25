package com.recallbox.dto;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Standard pagination envelope (rest-api-contracts.md): zero-based page, hasNext. */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages, boolean hasNext) {

    public static <S, T> PageResponse<T> of(Page<S> page, Function<S, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }

    /** Pages an already-loaded list (used for semantic search, which ranks a bounded result set). */
    public static <T> PageResponse<T> ofList(List<T> all, int page, int size) {
        int from = (int) Math.min((long) page * size, all.size());
        int to = Math.min(all.size(), from + size);
        int totalPages = size == 0 ? 0 : (int) Math.ceil(all.size() / (double) size);
        return new PageResponse<>(all.subList(from, to), page, size, all.size(), totalPages, page + 1 < totalPages);
    }

    public static <T> PageResponse<T> withItems(PageResponse<?> template, List<T> items) {
        return new PageResponse<>(items, template.page(), template.size(), template.totalItems(), template.totalPages(), template.hasNext());
    }
}
