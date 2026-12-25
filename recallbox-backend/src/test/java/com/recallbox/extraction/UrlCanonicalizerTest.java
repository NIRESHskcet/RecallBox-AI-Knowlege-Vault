package com.recallbox.extraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recallbox.entity.ResourceType;
import com.recallbox.exception.ApiException;
import org.junit.jupiter.api.Test;

class UrlCanonicalizerTest {

    @Test
    void lowercasesHostDropsFragmentDefaultPortAndTrackingParams() {
        assertThat(UrlCanonicalizer.canonicalize("HTTPS://Example.COM:443/Path?a=1&utm_source=x&b=2&fbclid=abc#frag"))
                .isEqualTo("https://example.com/Path?a=1&b=2");
    }

    @Test
    void emptyPathBecomesSlashAndNonDefaultPortIsKept() {
        assertThat(UrlCanonicalizer.canonicalize("http://example.com")).isEqualTo("http://example.com/");
        assertThat(UrlCanonicalizer.canonicalize("http://example.com:8080/x")).isEqualTo("http://example.com:8080/x");
    }

    @Test
    void keepsMeaningfulQueryParametersAndTrailingSlashOfNonRootPaths() {
        assertThat(UrlCanonicalizer.canonicalize("https://www.youtube.com/watch?v=abc123&t=30s")).isEqualTo("https://www.youtube.com/watch?v=abc123&t=30s");
        assertThat(UrlCanonicalizer.canonicalize("https://example.com/docs/")).isEqualTo("https://example.com/docs/");
    }

    @Test
    void removesQueryEntirelyWhenOnlyTrackingParamsRemain() {
        assertThat(UrlCanonicalizer.canonicalize("https://example.com/a?utm_medium=email&gclid=1")).isEqualTo("https://example.com/a");
    }

    @Test
    void rejectsNonHttpSchemesCredentialsAndGarbage() {
        for (String bad : new String[] {"ftp://example.com/x", "javascript:alert(1)", "file:///etc/passwd", "https://user:pw@example.com/", "not a url", "", "   ", "http://"}) {
            assertThatThrownBy(() -> UrlCanonicalizer.canonicalize(bad)).as(bad).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> UrlCanonicalizer.canonicalize(null)).isInstanceOf(ApiException.class);
    }

    @Test
    void detectsTypeFromHostAndHonoursArticleHintOnlyForOtherHosts() {
        assertThat(UrlCanonicalizer.detectType("https://github.com/spring-projects/spring-boot", null)).isEqualTo(ResourceType.GITHUB);
        assertThat(UrlCanonicalizer.detectType("https://www.youtube.com/watch?v=dQw4w9WgXcQ", null)).isEqualTo(ResourceType.YOUTUBE);
        assertThat(UrlCanonicalizer.detectType("https://youtu.be/dQw4w9WgXcQ", null)).isEqualTo(ResourceType.YOUTUBE);
        assertThat(UrlCanonicalizer.detectType("https://example.com/post", null)).isEqualTo(ResourceType.WEBSITE);
        assertThat(UrlCanonicalizer.detectType("https://example.com/post", ResourceType.ARTICLE)).isEqualTo(ResourceType.ARTICLE);
        assertThat(UrlCanonicalizer.detectType("https://github.com/a/b", ResourceType.ARTICLE)).isEqualTo(ResourceType.GITHUB);
    }
}
