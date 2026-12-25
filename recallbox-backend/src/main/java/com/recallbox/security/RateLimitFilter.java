package com.recallbox.security;

import com.recallbox.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Per-user limits on the costly endpoints (resource capture, semantic search, assistant). Not a Spring bean on purpose:
 * it is added to the security chain only, so it runs after authentication and is not double-registered as a servlet filter.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final AppProperties.RateLimit cfg;
    private final SlidingWindowRateLimiter limiter;
    private final ApiErrorWriter writer;

    public RateLimitFilter(AppProperties.RateLimit cfg, SlidingWindowRateLimiter limiter, ApiErrorWriter writer) {
        this.cfg = cfg;
        this.limiter = limiter;
        this.writer = writer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain) throws ServletException, IOException {
        String rule = null;
        int limit = 0;
        if (cfg.isEnabled() && "POST".equals(req.getMethod())) {
            String path = req.getRequestURI();
            if (path.equals("/api/v1/resources")) { rule = "resource-create"; limit = cfg.getResourceCreatePerMinute(); }
            else if (path.equals("/api/v1/search/semantic")) { rule = "semantic-search"; limit = cfg.getSemanticSearchPerMinute(); }
            else if (path.matches("/api/v1/assistant/conversations/[^/]+/messages")) { rule = "assistant"; limit = cfg.getAssistantPerMinute(); }
        }
        if (rule == null) { chain.doFilter(req, resp); return; }

        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        String who = a != null && a.isAuthenticated() && a.getName() != null ? a.getName() : req.getRemoteAddr();
        long retry = limiter.tryAcquire(rule + ":" + who, limit, Duration.ofMinutes(1));
        if (retry > 0) {
            resp.setHeader("Retry-After", String.valueOf(retry));
            writer.write(req, resp, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Please slow down.");
            return;
        }
        chain.doFilter(req, resp);
    }
}
