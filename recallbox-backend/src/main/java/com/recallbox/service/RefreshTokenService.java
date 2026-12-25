package com.recallbox.service;

import com.recallbox.config.AppProperties;
import com.recallbox.entity.RefreshToken;
import com.recallbox.exception.ApiException;
import com.recallbox.repository.RefreshTokenRepository;
import com.recallbox.util.Hashing;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opaque, rotating refresh tokens. Only SHA-256 hashes are stored. Re-use of a rotated token revokes the whole family. */
@Service
public class RefreshTokenService {

    public record Rotated(String rawToken, UUID userId) { }

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    private final RefreshTokenRepository repo;
    private final AppProperties props;

    public RefreshTokenService(RefreshTokenRepository repo, AppProperties props) {
        this.repo = repo;
        this.props = props;
    }

    @Transactional
    public String issue(UUID userId) {
        String raw = Hashing.randomToken();
        RefreshToken t = new RefreshToken();
        t.setUserId(userId);
        t.setTokenHash(Hashing.sha256Hex(raw));
        t.setExpiresAt(Instant.now().plus(props.getSecurity().getRefreshTokenTtl()));
        repo.save(t);
        return raw;
    }

    /** noRollbackFor: the "revoke everything" side effect of reuse detection must be committed even though we then throw. */
    @Transactional(noRollbackFor = ApiException.class)
    public Rotated rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) throw ApiException.unauthenticated("No refresh session.");
        RefreshToken current = repo.findByTokenHash(Hashing.sha256Hex(rawToken))
                .orElseThrow(() -> ApiException.unauthenticated("The refresh session is invalid."));
        Instant now = Instant.now();
        if (current.getRevokedAt() != null) {
            log.warn("Refresh token reuse detected for user {}; revoking all sessions", current.getUserId());
            repo.revokeAllForUser(current.getUserId(), now);
            throw ApiException.unauthenticated("The refresh session is no longer valid.");
        }
        if (!current.getExpiresAt().isAfter(now)) throw ApiException.unauthenticated("The refresh session has expired.");
        current.setRevokedAt(now);
        repo.save(current);
        return new Rotated(issue(current.getUserId()), current.getUserId());
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        Optional<RefreshToken> t = repo.findByTokenHash(Hashing.sha256Hex(rawToken));
        t.ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
                repo.save(token);
            }
        });
    }
}
