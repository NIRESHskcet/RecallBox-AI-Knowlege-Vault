package com.recallbox.extraction;

import com.recallbox.config.AppProperties;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

/**
 * The ONLY component that fetches user-supplied URLs. Safety properties:
 *  - http/https only, no credentials in URLs, ports limited to 80/443/8080/8443;
 *  - DNS is resolved by {@link SafeDnsResolver} which rejects private/loopback/link-local/metadata addresses at connect time;
 *  - redirects are followed manually (bounded) and every hop is re-validated;
 *  - response size and time are bounded; no cookies are stored.
 */
@Component
public class SafeHttpFetcher {

    public record Page(String finalUrl, int status, String contentType, String charset, byte[] body, boolean truncated) { }

    private static final Set<Integer> ALLOWED_PORTS = Set.of(80, 443, 8080, 8443);

    private final AppProperties.Extraction cfg;
    private final CloseableHttpClient client;

    public SafeHttpFetcher(AppProperties props) {
        this.cfg = props.getExtraction();
        PoolingHttpClientConnectionManager cm = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new SafeDnsResolver(cfg.isAllowPrivateAddresses()))
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.ofMilliseconds(cfg.getConnectTimeout().toMillis()))
                        .setSocketTimeout(Timeout.ofMilliseconds(cfg.getReadTimeout().toMillis()))
                        .build())
                .setMaxConnTotal(20)
                .setMaxConnPerRoute(4)
                .build();
        this.client = HttpClients.custom()
                .setConnectionManager(cm)
                .disableRedirectHandling()
                .disableCookieManagement()
                .setUserAgent(cfg.getUserAgent())
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setResponseTimeout(Timeout.ofMilliseconds(cfg.getReadTimeout().toMillis()))
                        .build())
                .build();
    }

    @PreDestroy
    void close() {
        try {
            client.close();
        } catch (IOException ignored) {
            // shutting down
        }
    }

    /** @param extraHeaders sent only to the original host (never forwarded across redirects to another host) */
    public Page fetch(String url, Map<String, String> extraHeaders) {
        URI current = URI.create(url);
        String originalHost = current.getHost();
        for (int hop = 0; hop <= cfg.getMaxRedirects(); hop++) {
            validate(current);
            HttpGet get = new HttpGet(current);
            get.setHeader("Accept", "text/html,application/xhtml+xml,text/plain;q=0.8,*/*;q=0.5");
            get.setHeader("Accept-Language", "en,*;q=0.5");
            if (extraHeaders != null && current.getHost() != null && current.getHost().equalsIgnoreCase(originalHost)) {
                extraHeaders.forEach(get::setHeader);
            }
            final URI requested = current;
            Object result;
            try {
                result = client.execute(get, response -> {
                    int code = response.getCode();
                    if (code >= 300 && code < 400 && code != 304) {
                        Header loc = response.getFirstHeader("Location");
                        if (loc == null) throw new ExtractionException(false, "Redirect without a Location header (HTTP " + code + ")");
                        return requested.resolve(loc.getValue().trim());
                    }
                    HttpEntity entity = response.getEntity();
                    byte[] body = new byte[0];
                    boolean truncated = false;
                    if (entity != null) {
                        try (InputStream in = entity.getContent()) {
                            ByteArrayOutputStream out = new ByteArrayOutputStream();
                            byte[] buf = new byte[8192];
                            long total = 0;
                            int n;
                            while ((n = in.read(buf)) != -1) {
                                if (total + n > cfg.getMaxResponseBytes()) {
                                    out.write(buf, 0, (int) (cfg.getMaxResponseBytes() - total));
                                    truncated = true;
                                    break;
                                }
                                out.write(buf, 0, n);
                                total += n;
                            }
                            body = out.toByteArray();
                        }
                    }
                    String ct = entity == null ? null : entity.getContentType();
                    return new Page(requested.toString(), code, ct, charsetOf(ct), body, truncated);
                });
            } catch (ExtractionException e) {
                throw e;
            } catch (UnknownHostException e) {
                throw new ExtractionException(false, "The host could not be resolved or is not a public address", e);
            } catch (IOException e) {
                throw new ExtractionException(true, "Network error while fetching the page: " + e.getClass().getSimpleName(), e);
            }
            if (result instanceof URI next) {
                current = next;
                continue;
            }
            Page page = (Page) result;
            classify(page.status());
            return page;
        }
        throw new ExtractionException(false, "Too many redirects (limit " + cfg.getMaxRedirects() + ")");
    }

    private void validate(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) throw new ExtractionException(false, "Unsupported URL scheme");
        if (uri.getHost() == null) throw new ExtractionException(false, "The URL has no host");
        if (uri.getRawUserInfo() != null) throw new ExtractionException(false, "URLs with credentials are not allowed");
        int port = uri.getPort() == -1 ? (scheme.equals("https") ? 443 : 80) : uri.getPort();
        if (!cfg.isAllowPrivateAddresses() && !ALLOWED_PORTS.contains(port)) {
            throw new ExtractionException(false, "Connections to port " + port + " are not allowed");
        }
    }

    private static void classify(int status) {
        if (status >= 200 && status < 300) return;
        if (status == 404 || status == 410) throw new ExtractionException(false, "Page not found (HTTP " + status + ")");
        if (status == 401 || status == 403) throw new ExtractionException(false, "The site refused access (HTTP " + status + ")");
        if (status == 429) throw new ExtractionException(true, "The site is rate limiting requests (HTTP 429)");
        if (status >= 500) throw new ExtractionException(true, "The site returned a server error (HTTP " + status + ")");
        throw new ExtractionException(false, "Unexpected HTTP status " + status);
    }

    static String charsetOf(String contentType) {
        if (contentType == null) return null;
        for (String part : contentType.split(";")) {
            String p = part.trim();
            if (p.toLowerCase(Locale.ROOT).startsWith("charset=")) return p.substring(8).replace("\"", "").trim();
        }
        return null;
    }
}
