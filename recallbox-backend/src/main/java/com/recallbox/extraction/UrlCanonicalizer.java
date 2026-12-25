package com.recallbox.extraction;

import com.recallbox.entity.ResourceType;
import com.recallbox.exception.ApiException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Canonical form used for duplicate detection and storage. Deliberately conservative ("do not remove meaningful query parameters"):
 * lower-case scheme and host, drop fragment and default port, normalize an empty path to "/", and remove ONLY well-known tracking parameters.
 */
public final class UrlCanonicalizer {

    private static final int MAX_LENGTH = 2048;
    private static final Set<String> TRACKING = Set.of("fbclid", "gclid", "dclid", "msclkid", "yclid", "mc_cid", "mc_eid", "igshid", "_hsenc", "_hsmi");

    private UrlCanonicalizer() { }

    public static String canonicalize(String input) {
        if (input == null || input.isBlank()) throw invalid();
        String trimmed = input.trim();
        if (trimmed.length() > MAX_LENGTH) throw invalid();
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            throw invalid();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) throw invalid();
        if (uri.getRawUserInfo() != null) throw invalid();               // credentials in URLs are never accepted
        String host = uri.getHost();
        if (host == null || host.isBlank()) throw invalid();
        host = host.toLowerCase(Locale.ROOT);

        int port = uri.getPort();
        if ((scheme.equals("http") && port == 80) || (scheme.equals("https") && port == 443)) port = -1;

        String path = uri.getRawPath();
        if (path == null || path.isEmpty()) path = "/";

        StringBuilder sb = new StringBuilder(scheme).append("://").append(host);
        if (port != -1) sb.append(':').append(port);
        sb.append(path);
        String query = cleanQuery(uri.getRawQuery());
        if (query != null && !query.isEmpty()) sb.append('?').append(query);
        return sb.toString();
    }

    static String cleanQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) return null;
        List<String> kept = new ArrayList<>();
        for (String part : rawQuery.split("&")) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String key = (eq >= 0 ? part.substring(0, eq) : part).toLowerCase(Locale.ROOT);
            if (key.startsWith("utm_") || TRACKING.contains(key)) continue;
            kept.add(part);
        }
        return String.join("&", kept);
    }

    /** Resource type from the host. A caller-supplied ARTICLE/WEBSITE hint is honoured only for non-GitHub/YouTube hosts. */
    public static ResourceType detectType(String canonicalUrl, ResourceType hint) {
        String host = URI.create(canonicalUrl).getHost();
        if (host == null) return ResourceType.WEBSITE;
        String h = host.startsWith("www.") ? host.substring(4) : host;
        if (h.equals("github.com")) return ResourceType.GITHUB;
        if (h.equals("youtube.com") || h.equals("m.youtube.com") || h.equals("music.youtube.com") || h.equals("youtu.be")) return ResourceType.YOUTUBE;
        if (hint == ResourceType.ARTICLE) return ResourceType.ARTICLE;
        return ResourceType.WEBSITE;
    }

    public static String hostOf(String url) {
        try {
            String h = URI.create(url).getHost();
            if (h == null) return null;
            h = h.toLowerCase(Locale.ROOT);
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ApiException invalid() {
        return ApiException.invalidField("url", "A valid HTTP or HTTPS URL is required.");
    }
}
