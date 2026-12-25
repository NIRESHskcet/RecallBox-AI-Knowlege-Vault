package com.recallbox.extraction;

/**
 * Normalized extraction result. {@code articleLike} lets the pipeline refine WEBSITE to ARTICLE.
 * Fields the page did not provide are null.
 */
public record ExtractedContent(
        String finalUrl,
        String title,
        String description,
        String author,
        String publishedAt,
        String siteName,
        String language,
        String thumbnailUrl,
        String text,
        boolean articleLike) { }
