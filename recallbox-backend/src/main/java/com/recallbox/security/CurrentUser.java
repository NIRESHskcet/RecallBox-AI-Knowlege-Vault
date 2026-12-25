package com.recallbox.security;

import com.recallbox.exception.ApiException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The authenticated user is ALWAYS derived from the verified token, never from request data. */
public final class CurrentUser {

    private CurrentUser() { }

    public static UUID id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || "anonymousUser".equals(auth.getName())) {
            throw ApiException.unauthenticated("Authentication is required.");
        }
        try {
            return UUID.fromString(auth.getName());
        } catch (IllegalArgumentException e) {
            throw ApiException.unauthenticated("The access token subject is not valid.");
        }
    }
}
