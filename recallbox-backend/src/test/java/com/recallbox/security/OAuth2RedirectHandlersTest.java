package com.recallbox.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.recallbox.config.AppProperties;
import com.recallbox.entity.User;
import com.recallbox.service.AuthService;
import com.recallbox.service.UserService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

class OAuth2RedirectHandlersTest {

    private static AppProperties propsWithFrontend(String baseUrl) {
        AppProperties p = new AppProperties();
        p.getFrontend().setBaseUrl(baseUrl);
        p.getSecurity().setCookieSecure(true);
        p.getSecurity().setCookieSameSite("None");
        return p;
    }

    private static OidcUser oidcUser() {
        OidcIdToken token = new OidcIdToken(
                "id-token",
                null,
                null,
                Map.of(
                        "sub", "google-sub-123",
                        "email", "user@example.com",
                        "email_verified", true,
                        "name", "Test User"));
        return new DefaultOidcUser(List.of(), token);
    }

    @Test
    void successHandlerRedirectsToConfiguredFrontendUrlAndNormalizesTrailingSlash() throws Exception {
        AppProperties props = propsWithFrontend("  https://recall-box-ai-knowlege-vault.vercel.app///  ");
        UserService users = mock(UserService.class);
        AuthService auth = mock(AuthService.class);
        AuthCookies cookies = new AuthCookies(props);
        when(users.upsertFromGoogle(any(), any(), any(), any())).thenReturn(new User());
        when(auth.startSession(any())).thenReturn("refresh-token");

        OAuth2LoginSuccessHandler handler = new OAuth2LoginSuccessHandler(users, auth, cookies, props);
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse resp = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(req, resp, new UsernamePasswordAuthenticationToken(oidcUser(), null, List.of()));

        assertThat(resp.getRedirectedUrl()).isEqualTo("https://recall-box-ai-knowlege-vault.vercel.app/auth/callback");
    }

    @Test
    void failureHandlerRedirectsToConfiguredFrontendUrlLoginError() throws Exception {
        AppProperties props = propsWithFrontend("https://recall-box-ai-knowlege-vault.vercel.app/");
        OAuth2LoginFailureHandler handler = new OAuth2LoginFailureHandler(props);
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse resp = new MockHttpServletResponse();

        handler.onAuthenticationFailure(req, resp, new BadCredentialsException("boom"));

        assertThat(resp.getRedirectedUrl()).isEqualTo("https://recall-box-ai-knowlege-vault.vercel.app/login?error=invalid");
    }
}
