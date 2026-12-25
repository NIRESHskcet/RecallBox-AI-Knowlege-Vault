package com.recallbox.dto;

/** Body of POST /auth/refresh. The frontend reads {@code accessToken}; the refresh token itself only travels in the HttpOnly cookie. */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) { }
