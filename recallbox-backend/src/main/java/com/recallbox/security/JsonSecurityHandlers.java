package com.recallbox.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** 401 and 403 responses in the documented JSON error format (instead of Spring's defaults / login redirects). */
@Component
public class JsonSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ApiErrorWriter writer;

    public JsonSecurityHandlers(ApiErrorWriter writer) { this.writer = writer; }

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse resp, AuthenticationException ex) throws IOException {
        writer.write(req, resp, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required or the access token is invalid or expired.");
    }

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse resp, AccessDeniedException ex) throws IOException {
        writer.write(req, resp, HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to perform this action.");
    }
}
