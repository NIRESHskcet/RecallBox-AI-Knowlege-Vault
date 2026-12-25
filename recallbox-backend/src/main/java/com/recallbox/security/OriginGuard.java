package com.recallbox.security;

import com.recallbox.config.AppProperties;
import com.recallbox.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * CSRF defence for the cookie-authenticated endpoints (/auth/refresh, /auth/logout): browsers always send Origin on
 * cross-site POSTs, so a present-but-untrusted Origin is rejected. Combined with SameSite cookies this replaces a CSRF token,
 * which the frontend contract does not define. Requests without an Origin header (non-browser clients) are allowed:
 * they cannot ride a victim's cookies.
 */
@Component
public class OriginGuard {

    private final AppProperties props;

    public OriginGuard(AppProperties props) { this.props = props; }

    public void assertTrusted(HttpServletRequest req) {
        String origin = req.getHeader("Origin");
        if (origin == null || origin.isBlank()) return;
        String normalized = origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin;
        boolean ok = props.getCors().getAllowedOrigins().stream()
                .map(o -> o.endsWith("/") ? o.substring(0, o.length() - 1) : o)
                .anyMatch(normalized::equalsIgnoreCase);
        if (!ok) throw ApiException.forbidden("Untrusted request origin.");
    }
}
