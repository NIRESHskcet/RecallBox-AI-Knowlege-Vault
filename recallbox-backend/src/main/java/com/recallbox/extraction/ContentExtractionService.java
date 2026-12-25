package com.recallbox.extraction;

import com.recallbox.entity.ResourceType;
import java.util.Locale;
import org.springframework.stereotype.Service;

/** Chooses the right extractor for a resource type and returns normalized content. Never called inside a database transaction. */
@Service
public class ContentExtractionService {

    private final SafeHttpFetcher fetcher;
    private final HtmlContentExtractor html;
    private final GitHubExtractor github;
    private final YouTubeExtractor youtube;

    public ContentExtractionService(SafeHttpFetcher fetcher, HtmlContentExtractor html, GitHubExtractor github, YouTubeExtractor youtube) {
        this.fetcher = fetcher;
        this.html = html;
        this.github = github;
        this.youtube = youtube;
    }

    public ExtractedContent extract(ResourceType type, String url) {
        ExtractedContent result = null;
        if (type == ResourceType.GITHUB) result = github.extract(url).orElse(null);
        else if (type == ResourceType.YOUTUBE) result = youtube.extract(url).orElse(null);
        if (result == null) result = extractPage(url);
        if (result.text() == null || result.text().trim().length() < 20) {
            throw new ExtractionException(false, "No readable text content was found on this page");
        }
        return result;
    }

    private ExtractedContent extractPage(String url) {
        SafeHttpFetcher.Page page = fetcher.fetch(url, null);
        String ct = page.contentType() == null ? "" : page.contentType().toLowerCase(Locale.ROOT);
        boolean htmlLike = ct.isEmpty() || ct.contains("text/html") || ct.contains("application/xhtml");
        if (htmlLike) return html.extract(page.body(), page.charset(), page.finalUrl());
        if (ct.startsWith("text/plain")) {
            String text = new String(page.body(), java.nio.charset.StandardCharsets.UTF_8).trim();
            return new ExtractedContent(page.finalUrl(), null, null, null, null, UrlCanonicalizer.hostOf(page.finalUrl()), null, null, text, false);
        }
        throw new ExtractionException(false, "Unsupported content type: " + ct.split(";")[0]);
    }
}
