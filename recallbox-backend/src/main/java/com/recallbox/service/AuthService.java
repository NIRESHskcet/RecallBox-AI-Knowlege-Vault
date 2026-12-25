package com.recallbox.service;

import com.recallbox.entity.User;
import com.recallbox.security.JwtService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    public record Session(String accessToken, long expiresInSeconds, String refreshToken) { }

    private final RefreshTokenService refreshTokens;
    private final UserService users;
    private final JwtService jwt;

    public AuthService(RefreshTokenService refreshTokens, UserService users, JwtService jwt) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.jwt = jwt;
    }

    /** Rotates the refresh token and mints a new access token. */
    @Transactional(noRollbackFor = com.recallbox.exception.ApiException.class)
    public Session refresh(String rawRefreshToken) {
        RefreshTokenService.Rotated rotated = refreshTokens.rotate(rawRefreshToken);
        User user = users.getActive(rotated.userId());
        return new Session(jwt.createAccessToken(user.getId(), user.getEmail()), jwt.accessTokenTtlSeconds(), rotated.rawToken());
    }

    public String startSession(User user) {
        return refreshTokens.issue(user.getId());
    }

    public void logout(String rawRefreshToken) {
        refreshTokens.revoke(rawRefreshToken);
    }
}
