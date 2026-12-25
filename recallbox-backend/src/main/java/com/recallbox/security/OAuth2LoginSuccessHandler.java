package com.recallbox.security;

import com.recallbox.config.AppProperties;
import com.recallbox.entity.User;
import com.recallbox.exception.ApiException;
import com.recallbox.service.AuthService;
import com.recallbox.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * After Google verifies the user: upsert the account, set the refresh cookie, drop the temporary OAuth session and redirect the
 * browser to the frontend. NO token is placed in the URL; the frontend then calls POST /auth/refresh to obtain its access token.
 */
@Component
public class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2LoginSuccessHandler.class);

    private final UserService users;
    private final AuthService auth;
    private final AuthCookies cookies;
    private final AppProperties props;

    public OAuth2LoginSuccessHandler(UserService users, AuthService auth, AuthCookies cookies, AppProperties props) {
        this.users = users;
        this.auth = auth;
        this.cookies = cookies;
        this.props = props;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest req, HttpServletResponse resp, Authentication authentication) throws IOException {
        String target;
        try {
            if (!(authentication.getPrincipal() instanceof OidcUser oidc)) {
                throw ApiException.forbidden("Unexpected identity provider response.");
            }
            if (!Boolean.TRUE.equals(oidc.getEmailVerified()) || oidc.getEmail() == null) {
                throw ApiException.forbidden("The Google account email is not verified.");
            }
            User user = users.upsertFromGoogle(oidc.getSubject(), oidc.getEmail(), oidc.getFullName(), oidc.getPicture());
            cookies.write(resp, auth.startSession(user));
            target = UriComponentsBuilder.fromUriString(props.getFrontend().getBaseUrl())
                    .path(props.getFrontend().getCallbackPath()).build().toUriString();
        } catch (ApiException e) {
            log.warn("Google sign-in rejected: {}", e.getMessage());
            target = UriComponentsBuilder.fromUriString(props.getFrontend().getBaseUrl())
                    .path(props.getFrontend().getLoginPath()).queryParam("error", "access_denied").build().toUriString();
        } finally {
            HttpSession session = req.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
        }
        resp.sendRedirect(target);
    }
}
