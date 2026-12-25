package com.recallbox.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.config.AppProperties;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;

/**
 * Turns an HTML page into clean text plus identity metadata: removes navigation, footers, ads, cookie banners, pop-ups and scripts,
 * then reads the main content (article/main/body) block by block.
 */
@Component
public class HtmlContentExtractor {

    private static final Set<String> NOISE_WORDS = Set.of("cookie", "cookies", "consent", "gdpr", "advert", "advertisement", "ads", "ad", "adsbygoogle",
            "sponsor", "sponsored", "newsletter", "popup", "modal", "banner", "breadcrumb", "breadcrumbs", "share", "social", "subscribe");
    private static final Set<String> ROLE_NOISE = Set.of("navigation", "banner", "contentinfo", "complementary", "dialog", "alertdialog", "search");
    private static final Set<String> NEVER_REMOVE = Set.of("html", "body", "article", "main");

    private final ObjectMapper mapper;
    private final int maxChars;

    public HtmlContentExtractor(ObjectMapper mapper, AppProperties props) {
        this.mapper = mapper;
        this.maxChars = props.getExtraction().getMaxTextChars();
    }

    public ExtractedContent extract(byte[] body, String charset, String finalUrl) {
        try {
            Document doc = Jsoup.parse(new ByteArrayInputStream(body), charset, finalUrl);
            return extractFrom(doc, finalUrl);
        } catch (IOException e) {
            throw new ExtractionException(false, "The page could not be parsed", e);
        }
    }

    public ExtractedContent extract(String html, String finalUrl) {
        return extractFrom(Jsoup.parse(html, finalUrl), finalUrl);
    }

    ExtractedContent extractFrom(Document doc, String finalUrl) {
        // Metadata is read BEFORE cleanup because cleanup removes <script> (JSON-LD) and some header elements.
        String title = firstNonBlank(meta(doc, "property", "og:title"), meta(doc, "name", "twitter:title"), doc.title());
        String description = firstNonBlank(meta(doc, "name", "description"), meta(doc, "property", "og:description"), meta(doc, "name", "twitter:description"));
        JsonNode ld = readJsonLd(doc);
        String author = firstNonBlank(meta(doc, "name", "author"), meta(doc, "property", "article:author"), jsonLdAuthor(ld));
        String published = firstNonBlank(meta(doc, "property", "article:published_time"), meta(doc, "name", "date"),
                meta(doc, "property", "og:updated_time"), jsonLdText(ld, "datePublished"), firstTimeDatetime(doc));
        String siteName = firstNonBlank(meta(doc, "property", "og:site_name"), UrlCanonicalizer.hostOf(finalUrl));
        String language = firstNonBlank(doc.select("html").attr("lang"), meta(doc, "property", "og:locale"));
        String image = firstNonBlank(meta(doc, "property", "og:image"), meta(doc, "name", "twitter:image"));
        String thumbnail = image == null ? null : absolute(doc, image);
        boolean articleLike = "article".equalsIgnoreCase(meta(doc, "property", "og:type")) || ldTypeContains(ld, "Article") || ldTypeContains(ld, "BlogPosting")
                || ldTypeContains(ld, "NewsArticle");

        removeNoise(doc);
        String text = readText(doc);
        return new ExtractedContent(finalUrl, clip(title, 500), clip(description, 2000), clip(author, 255), clip(published, 64), clip(siteName, 255),
                clip(language, 20), thumbnail, text, articleLike);
    }

    private void removeNoise(Document doc) {
        doc.select("script, style, noscript, iframe, form, svg, canvas, template, nav, footer, aside, dialog, object, embed, button, select").remove();
        List<Element> doomed = new ArrayList<>();
        for (Element e : doc.getAllElements()) {
            if (NEVER_REMOVE.contains(e.tagName())) continue;
            if (ROLE_NOISE.contains(e.attr("role").toLowerCase(Locale.ROOT)) || "true".equalsIgnoreCase(e.attr("aria-modal")) || e.hasAttr("hidden")
                    || "true".equalsIgnoreCase(e.attr("aria-hidden"))) {
                doomed.add(e);
                continue;
            }
            if (looksLikeNoise(e)) doomed.add(e);
        }
        for (Element e : doomed) e.remove();
    }

    static boolean looksLikeNoise(Element e) {
        List<String> tokens = new ArrayList<>();
        for (String c : e.classNames()) tokens.add(c);
        if (!e.id().isEmpty()) tokens.add(e.id());
        for (String t : tokens) {
            for (String word : t.toLowerCase(Locale.ROOT).split("[-_ ]+")) {
                if (NOISE_WORDS.contains(word)) return true;
            }
        }
        return false;
    }

    private String readText(Document doc) {
        Element root = pickMain(doc);
        String text = collect(root);
        if (text.length() < 200 && doc.body() != null && root != doc.body()) {
            String fromBody = collect(doc.body());
            if (fromBody.length() > text.length()) text = fromBody;
        }
        if (text.isBlank() && doc.body() != null) text = doc.body().text();
        text = text.replaceAll("[ \\t\\u00a0]+", " ").replaceAll("\\n{3,}", "\n\n").trim();
        return text.length() > maxChars ? text.substring(0, maxChars) : text;
    }

    private Element pickMain(Document doc) {
        for (String selector : List.of("article", "main", "[role=main]", ".post-content", ".entry-content", ".article-body", "#content")) {
            Elements found = doc.select(selector);
            Element best = null;
            for (Element el : found) if (best == null || el.text().length() > best.text().length()) best = el;
            if (best != null && best.text().length() >= 200) return best;
        }
        return doc.body() != null ? doc.body() : doc;
    }

    private static String collect(Element root) {
        List<String> lines = new ArrayList<>();
        String previous = null;
        for (Element el : root.select("h1, h2, h3, h4, h5, h6, p, li, pre")) {
            String t = el.text().trim();
            if (t.length() < 2 || t.equals(previous)) continue;
            lines.add(t);
            previous = t;
        }
        return String.join("\n\n", lines);
    }

    private static String meta(Document doc, String attr, String name) {
        Element m = doc.selectFirst("meta[" + attr + "=" + name + "]");
        if (m == null) return null;
        String v = m.attr("content").trim();
        return v.isEmpty() ? null : v;
    }

    private static String firstTimeDatetime(Document doc) {
        Element t = doc.selectFirst("time[datetime]");
        return t == null ? null : t.attr("datetime").trim();
    }

    private static String absolute(Document doc, String maybeRelative) {
        Element probe = doc.createElement("a").attr("href", maybeRelative);
        String abs = probe.absUrl("href");
        return abs.isEmpty() ? maybeRelative : abs;
    }

    private JsonNode readJsonLd(Document doc) {
        for (Element s : doc.select("script[type=application/ld+json]")) {
            try {
                JsonNode n = mapper.readTree(s.data());
                if (n.isArray() && n.size() > 0) n = n.get(0);
                if (n.has("@graph") && n.get("@graph").isArray() && n.get("@graph").size() > 0) {
                    for (JsonNode g : n.get("@graph")) {
                        if (ldTypeContains(g, "Article") || ldTypeContains(g, "BlogPosting") || ldTypeContains(g, "NewsArticle")) return g;
                    }
                }
                if (n.isObject()) return n;
            } catch (IOException | RuntimeException ignored) {
                // malformed JSON-LD is common; ignore
            }
        }
        return null;
    }

    private static boolean ldTypeContains(JsonNode ld, String type) {
        if (ld == null) return false;
        JsonNode t = ld.get("@type");
        if (t == null) return false;
        if (t.isArray()) {
            for (JsonNode x : t) if (x.asText("").contains(type)) return true;
            return false;
        }
        return t.asText("").contains(type);
    }

    private static String jsonLdText(JsonNode ld, String field) {
        if (ld == null || !ld.hasNonNull(field)) return null;
        String v = ld.get(field).asText("").trim();
        return v.isEmpty() ? null : v;
    }

    private static String jsonLdAuthor(JsonNode ld) {
        if (ld == null || !ld.has("author")) return null;
        JsonNode a = ld.get("author");
        if (a.isArray() && a.size() > 0) a = a.get(0);
        if (a.isTextual()) return a.asText();
        return a.hasNonNull("name") ? a.get("name").asText() : null;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }

    private static String clip(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
