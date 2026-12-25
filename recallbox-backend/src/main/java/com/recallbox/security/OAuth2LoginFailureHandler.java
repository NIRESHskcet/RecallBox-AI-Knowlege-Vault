package com.recallbox.security;

import com.recallbox.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/** Redirects to the frontend login page with ?error=access_denied (user declined) or ?error=invalid (anything else). */
@Component
public class OAuth2LoginFailureHandler implements AuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2LoginFailureHandler.class);

    private final AppProperties props;

    public OAuth2LoginFailureHandler(AppProperties props) { this.props = props; }

    @Override
    public void onAuthenticationFailure(HttpServletRequest req, HttpServletResponse resp, AuthenticationException ex) throws IOException {
        String code = "invalid";
        if (ex instanceof OAuth2AuthenticationException oae && oae.getError() != null && "access_denied".equals(oae.getError().getErrorCode())) {
            code = "access_denied";
        }
        String target = UriComponentsBuilder.fromUriString(props.getFrontend().normalizedBaseUrl())
                .path(props.getFrontend().getLoginPath()).queryParam("error", code).build().toUriString();
        log.warn("Google sign-in failed ({}): {}; redirecting to {}", code, ex.getClass().getSimpleName(), target);
        var session = req.getSession(false);
        if (session != null) session.invalidate();
        resp.sendRedirect(target);
    }
}
