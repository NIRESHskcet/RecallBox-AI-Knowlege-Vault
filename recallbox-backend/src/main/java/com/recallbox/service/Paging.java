package com.recallbox.service;

import com.recallbox.exception.ApiException;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Bounded, allow-listed pagination (page is zero-based; default size 20, max 100). */
public final class Paging {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    private static final Map<String, String> SORTABLE = Map.of("createdAt", "createdAt", "title", "title");

    private Paging() { }

    public static Pageable of(Integer page, Integer size, String sort) {
        int p = page == null ? 0 : page;
        int s = size == null ? DEFAULT_SIZE : size;
        if (p < 0) throw ApiException.invalidField("page", "page must be >= 0");
        if (s < 1 || s > MAX_SIZE) throw ApiException.invalidField("size", "size must be between 1 and " + MAX_SIZE);
        return PageRequest.of(p, s, parseSort(sort));
    }

    public static Pageable unsorted(Integer page, Integer size) {
        int p = page == null ? 0 : page;
        int s = size == null ? DEFAULT_SIZE : size;
        if (p < 0) throw ApiException.invalidField("page", "page must be >= 0");
        if (s < 1 || s > MAX_SIZE) throw ApiException.invalidField("size", "size must be between 1 and " + MAX_SIZE);
        return PageRequest.of(p, s);
    }

    static Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        String[] parts = sort.split(",");
        String property = SORTABLE.get(parts[0].trim());
        if (property == null || parts.length > 2) throw ApiException.invalidField("sort", "Allowed sort values: createdAt,desc | createdAt,asc | title,asc | title,desc");
        String dir = parts.length == 2 ? parts[1].trim().toLowerCase() : "asc";
        if (!dir.equals("asc") && !dir.equals("desc")) throw ApiException.invalidField("sort", "Direction must be asc or desc");
        Sort.Order order = dir.equals("asc") ? Sort.Order.asc(property) : Sort.Order.desc(property);
        return Sort.by(order, Sort.Order.desc("id"));      // id tiebreaker keeps pages stable
    }
}
