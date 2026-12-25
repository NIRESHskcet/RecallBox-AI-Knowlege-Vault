package com.recallbox.security;

import com.recallbox.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** The refresh token lives only in an HttpOnly cookie scoped to /api/v1/auth. */
@Component
public class AuthCookies {

    public static final String PATH = "/api/v1/auth";

    private final AppProperties props;

    public AuthCookies(AppProperties props) { this.props = props; }

    public void write(HttpServletResponse resp, String rawToken) {
        resp.addHeader(HttpHeaders.SET_COOKIE, build(rawToken, props.getSecurity().getRefreshTokenTtl()).toString());
    }

    public void clear(HttpServletResponse resp) {
        resp.addHeader(HttpHeaders.SET_COOKIE, build("", Duration.ZERO).toString());
    }

    public Optional<String> read(HttpServletRequest req) {
        Cookie[] cookies = req.getCookies();
        if (cookies == null) return Optional.empty();
        for (Cookie c : cookies) {
            if (props.getSecurity().getRefreshCookieName().equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                return Optional.of(c.getValue());
            }
        }
        return Optional.empty();
    }

    private ResponseCookie build(String value, Duration maxAge) {
        AppProperties.Security s = props.getSecurity();
        ResponseCookie.ResponseCookieBuilder b = ResponseCookie.from(s.getRefreshCookieName(), value)
                .httpOnly(true)
                .secure(s.isCookieSecure())
                .sameSite(s.getCookieSameSite())
                .path(PATH)
                .maxAge(maxAge);
        if (s.getCookieDomain() != null && !s.getCookieDomain().isBlank()) b.domain(s.getCookieDomain());
        return b.build();
    }
}
