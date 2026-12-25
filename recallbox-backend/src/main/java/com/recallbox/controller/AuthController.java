package com.recallbox.controller;

import com.recallbox.dto.TokenResponse;
import com.recallbox.security.AuthCookies;
import com.recallbox.security.OriginGuard;
import com.recallbox.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
@SecurityRequirements
public class AuthController {

    private final AuthService auth;
    private final AuthCookies cookies;
    private final OriginGuard originGuard;

    public AuthController(AuthService auth, AuthCookies cookies, OriginGuard originGuard) {
        this.auth = auth;
        this.cookies = cookies;
        this.originGuard = originGuard;
    }

    @Operation(summary = "Start Google OAuth login (302 redirect to Google)")
    @GetMapping("/google")
    public void startGoogle(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.sendRedirect(req.getContextPath() + "/oauth2/authorization/google");
    }

    @Operation(summary = "Refresh the application session using the secure refresh cookie")
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(HttpServletRequest req, HttpServletResponse resp) {
        originGuard.assertTrusted(req);
        String raw = cookies.read(req).orElse(null);
        try {
            AuthService.Session s = auth.refresh(raw);
            cookies.write(resp, s.refreshToken());
            resp.setHeader("Cache-Control", "no-store");
            return ResponseEntity.ok(new TokenResponse(s.accessToken(), "Bearer", s.expiresInSeconds()));
        } catch (com.recallbox.exception.ApiException e) {
            if (e.getStatus() == HttpStatus.UNAUTHORIZED) cookies.clear(resp);
            throw e;
        }
    }

    @Operation(summary = "Revoke the current refresh session (idempotent)")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest req, HttpServletResponse resp) {
        originGuard.assertTrusted(req);
        cookies.read(req).ifPresent(auth::logout);
        cookies.clear(resp);
        return ResponseEntity.noContent().build();
    }
}
