package com.recallbox.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.config.AppProperties;
import org.junit.jupiter.api.Test;

class HtmlContentExtractorTest {

    private static final String PAGE = """
            <!doctype html>
            <html lang="en">
            <head>
              <title>Fallback title</title>
              <meta property="og:title" content="Designing Calm Interfaces">
              <meta name="description" content="Whitespace and progressive disclosure.">
              <meta property="og:site_name" content="Example Mag">
              <meta property="og:type" content="article">
              <meta property="og:image" content="/img/cover.png">
              <meta property="article:published_time" content="2026-10-24T08:00:00Z">
              <script type="application/ld+json">{"@type":"Article","author":{"@type":"Person","name":"Ada Lovelace"}}</script>
              <script>window.tracking = "SHOULD NOT APPEAR";</script>
            </head>
            <body>
              <nav><a href="/">Home</a><a href="/about">About us navigation</a></nav>
              <div class="cookie-banner">We use cookies. Accept all cookies now.</div>
              <div id="newsletter-popup">Subscribe to our newsletter!</div>
              <article>
                <h1>Designing Calm Interfaces</h1>
                <p>Good interfaces reduce cognitive load by using whitespace deliberately and revealing detail progressively as people need it.</p>
                <p>Soft elevation signals hierarchy without heavy borders, which keeps dense knowledge tools feeling quiet and approachable for daily use.</p>
                <blockquote><p>Simplicity is the ultimate sophistication.</p></blockquote>
                <ul><li>Use consistent spacing</li><li>Prefer subtle shadows</li></ul>
              </article>
              <aside>Related: ten more articles you might like</aside>
              <footer>Copyright footer text, all rights reserved.</footer>
            </body>
            </html>
            """;

    private final HtmlContentExtractor extractor = new HtmlContentExtractor(new ObjectMapper(), new AppProperties());

    @Test
    void extractsIdentityMetadata() {
        ExtractedContent c = extractor.extract(PAGE, "https://www.example.com/posts/calm");
        assertThat(c.title()).isEqualTo("Designing Calm Interfaces");
        assertThat(c.description()).isEqualTo("Whitespace and progressive disclosure.");
        assertThat(c.siteName()).isEqualTo("Example Mag");
        assertThat(c.language()).isEqualTo("en");
        assertThat(c.author()).isEqualTo("Ada Lovelace");
        assertThat(c.publishedAt()).isEqualTo("2026-10-24T08:00:00Z");
        assertThat(c.thumbnailUrl()).isEqualTo("https://www.example.com/img/cover.png");
        assertThat(c.articleLike()).isTrue();
    }

    @Test
    void removesNavigationFootersBannersPopupsAndScripts() {
        String text = extractor.extract(PAGE, "https://www.example.com/posts/calm").text();
        assertThat(text).contains("reduce cognitive load").contains("Soft elevation").contains("Use consistent spacing");
        assertThat(text).doesNotContain("cookies").doesNotContain("newsletter").doesNotContain("Copyright footer")
                .doesNotContain("SHOULD NOT APPEAR").doesNotContain("About us navigation").doesNotContain("ten more articles");
    }

    @Test
    void doesNotDuplicateBlockquoteText() {
        String text = extractor.extract(PAGE, "https://www.example.com/x").text();
        assertThat(text.split("Simplicity is the ultimate sophistication").length - 1).isEqualTo(1);
    }

    @Test
    void fallsBackToBodyWhenThereIsNoArticleElement() {
        String html = "<html><body><div><p>" + "A reasonably long paragraph of plain page text. ".repeat(10) + "</p></div></body></html>";
        assertThat(extractor.extract(html, "https://example.org/").text()).contains("reasonably long paragraph");
    }

    @Test
    void respectsMaximumTextLength() {
        AppProperties props = new AppProperties();
        props.getExtraction().setMaxTextChars(300);
        String html = "<html><body><article>" + "<p>Sentence number one is here for the length test.</p>".repeat(50) + "</article></body></html>";
        assertThat(new HtmlContentExtractor(new ObjectMapper(), props).extract(html, "https://example.org/").text().length()).isLessThanOrEqualTo(300);
    }
}
