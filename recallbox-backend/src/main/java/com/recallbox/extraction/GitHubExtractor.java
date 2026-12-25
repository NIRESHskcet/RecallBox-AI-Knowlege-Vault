package com.recallbox.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.config.AppProperties;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** GitHub repositories via the public REST API (repo metadata + README). Set GITHUB_TOKEN to raise rate limits. */
@Component
public class GitHubExtractor {

    public record Repo(String owner, String name) { }

    private final SafeHttpFetcher fetcher;
    private final ObjectMapper mapper;
    private final AppProperties.Extraction cfg;

    public GitHubExtractor(SafeHttpFetcher fetcher, ObjectMapper mapper, AppProperties props) {
        this.fetcher = fetcher;
        this.mapper = mapper;
        this.cfg = props.getExtraction();
    }

    /** github.com/{owner}/{repo}[/anything]; returns empty for profile pages, orgs, or reserved paths. */
    public static Optional<Repo> parse(String url) {
        URI u = URI.create(url);
        String path = u.getPath() == null ? "" : u.getPath();
        String[] seg = path.split("/");
        List<String> parts = new ArrayList<>();
        for (String s : seg) if (!s.isEmpty()) parts.add(s);
        if (parts.size() < 2) return Optional.empty();
        String owner = parts.get(0);
        String name = parts.get(1);
        if (name.endsWith(".git")) name = name.substring(0, name.length() - 4);
        if (List.of("orgs", "settings", "marketplace", "topics", "sponsors", "features", "about", "search", "notifications").contains(owner)) return Optional.empty();
        if (!owner.matches("[A-Za-z0-9-_.]+") || !name.matches("[A-Za-z0-9-_.]+")) return Optional.empty();
        return Optional.of(new Repo(owner, name));
    }

    public Optional<ExtractedContent> extract(String url) {
        Optional<Repo> parsed = parse(url);
        if (parsed.isEmpty()) return Optional.empty();      // caller falls back to generic page extraction
        Repo repo = parsed.get();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/vnd.github+json");
        headers.put("X-GitHub-Api-Version", "2022-11-28");
        if (cfg.getGithubToken() != null && !cfg.getGithubToken().isBlank()) headers.put("Authorization", "Bearer " + cfg.getGithubToken());

        String api = "https://api.github.com/repos/" + repo.owner() + "/" + repo.name();
        SafeHttpFetcher.Page meta = fetchApi(api, headers);
        JsonNode json;
        try {
            json = mapper.readTree(meta.body());
        } catch (IOException e) {
            throw new ExtractionException(true, "GitHub returned an unreadable response", e);
        }

        String readme = "";
        try {
            Map<String, String> rawHeaders = new LinkedHashMap<>(headers);
            rawHeaders.put("Accept", "application/vnd.github.raw+json");
            SafeHttpFetcher.Page r = fetchApi(api + "/readme", rawHeaders);
            readme = new String(r.body(), StandardCharsets.UTF_8);
        } catch (ExtractionException e) {
            if (e.isRetryable()) throw e;                    // README is optional only when it genuinely does not exist
        }

        String description = text(json, "description");
        String fullName = text(json, "full_name") != null ? text(json, "full_name") : repo.owner() + "/" + repo.name();
        StringBuilder body = new StringBuilder(fullName);
        if (description != null) body.append("\n\n").append(description);
        List<String> topics = new ArrayList<>();
        for (JsonNode t : json.path("topics")) topics.add(t.asText());
        if (!topics.isEmpty()) body.append("\n\nTopics: ").append(String.join(", ", topics));
        String lang = text(json, "language");
        if (lang != null) body.append("\nPrimary language: ").append(lang);
        if (!readme.isBlank()) body.append("\n\nREADME\n\n").append(readme);
        String text = body.length() > cfg.getMaxTextChars() ? body.substring(0, cfg.getMaxTextChars()) : body.toString();

        String htmlUrl = text(json, "html_url") != null ? text(json, "html_url") : url;
        String title = description != null ? fullName + ": " + description : fullName;
        return Optional.of(new ExtractedContent(htmlUrl, clip(title, 500), clip(description, 2000), clip(text(json.path("owner"), "login"), 255),
                text(json, "pushed_at"), "GitHub", null, text(json.path("owner"), "avatar_url"), text, false));
    }

    private SafeHttpFetcher.Page fetchApi(String apiUrl, Map<String, String> headers) {
        try {
            return fetcher.fetch(apiUrl, headers);
        } catch (ExtractionException e) {
            // GitHub signals rate limiting with 403 (not retryable by the generic classifier), so map it explicitly.
            if (!e.isRetryable() && e.getMessage() != null && e.getMessage().contains("HTTP 403")) {
                throw new ExtractionException(true, "GitHub API access was refused or rate limited (HTTP 403); set GITHUB_TOKEN to raise limits", e);
            }
            throw e;
        }
    }

    private static String text(JsonNode n, String field) {
        if (n == null || !n.hasNonNull(field)) return null;
        String v = n.get(field).asText("").trim();
        return v.isEmpty() ? null : v;
    }

    private static String clip(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
