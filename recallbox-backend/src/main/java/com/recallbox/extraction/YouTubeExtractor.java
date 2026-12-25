package com.recallbox.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * YouTube videos: public metadata only (title, channel, thumbnail from oEmbed; description from the watch page's meta tags).
 * Transcripts are NOT extracted (no permitted, reliable source is implemented), so summaries are based on title + description.
 */
@Component
public class YouTubeExtractor {

    private static final Pattern ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");

    private final SafeHttpFetcher fetcher;
    private final HtmlContentExtractor html;
    private final ObjectMapper mapper;

    public YouTubeExtractor(SafeHttpFetcher fetcher, HtmlContentExtractor html, ObjectMapper mapper) {
        this.fetcher = fetcher;
        this.html = html;
        this.mapper = mapper;
    }

    public static Optional<String> videoId(String url) {
        URI u = URI.create(url);
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase();
        String path = u.getPath() == null ? "" : u.getPath();
        String candidate = null;
        if (host.equals("youtu.be")) {
            candidate = path.startsWith("/") ? path.substring(1) : path;
            int slash = candidate.indexOf('/');
            if (slash > 0) candidate = candidate.substring(0, slash);
        } else if (path.equals("/watch")) {
            String q = u.getRawQuery() == null ? "" : u.getRawQuery();
            Matcher m = Pattern.compile("(?:^|&)v=([^&]+)").matcher(q);
            if (m.find()) candidate = m.group(1);
        } else {
            Matcher m = Pattern.compile("^/(?:shorts|embed|live|v)/([^/?]+)").matcher(path);
            if (m.find()) candidate = m.group(1);
        }
        return candidate != null && ID.matcher(candidate).matches() ? Optional.of(candidate) : Optional.empty();
    }

    public Optional<ExtractedContent> extract(String url) {
        Optional<String> id = videoId(url);
        if (id.isEmpty()) return Optional.empty();           // channel/playlist pages: generic extraction
        String watch = "https://www.youtube.com/watch?v=" + id.get();

        String title = null;
        String channel = null;
        String thumb = null;
        ExtractionException oembedFailure = null;
        try {
            String api = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(watch, StandardCharsets.UTF_8);
            SafeHttpFetcher.Page p = fetcher.fetch(api, null);
            JsonNode j = mapper.readTree(p.body());
            title = j.path("title").asText(null);
            channel = j.path("author_name").asText(null);
            thumb = j.path("thumbnail_url").asText(null);
        } catch (ExtractionException e) {
            oembedFailure = e;
        } catch (IOException e) {
            oembedFailure = new ExtractionException(true, "YouTube returned an unreadable response", e);
        }

        String description = null;
        String published = null;
        String language = null;
        try {
            SafeHttpFetcher.Page page = fetcher.fetch(watch, null);
            if (page.finalUrl().contains("youtube.com/watch")) {   // ignore consent/interstitial pages
                ExtractedContent c = html.extract(page.body(), page.charset(), page.finalUrl());
                description = c.description();
                published = c.publishedAt();
                language = c.language();
                if (title == null) title = c.title();
                if (thumb == null) thumb = c.thumbnailUrl();
            }
        } catch (ExtractionException e) {
            if (title == null) throw oembedFailure != null ? oembedFailure : e;   // nothing usable from either source
        }
        if (title == null) throw oembedFailure != null ? oembedFailure : new ExtractionException(false, "No metadata is available for this video");

        StringBuilder text = new StringBuilder(title);
        if (channel != null) text.append("\nChannel: ").append(channel);
        if (description != null) text.append("\n\n").append(description);
        return Optional.of(new ExtractedContent(watch, title, description, channel, published, "YouTube", language, thumb, text.toString(), false));
    }
}
