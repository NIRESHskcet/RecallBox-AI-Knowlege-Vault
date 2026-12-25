package com.recallbox.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.recallbox.config.AppProperties;
import com.recallbox.entity.RefreshToken;
import com.recallbox.exception.ApiException;
import com.recallbox.repository.RefreshTokenRepository;
import com.recallbox.service.RefreshTokenService;
import com.recallbox.util.Hashing;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RefreshTokenServiceTest {

    private RefreshTokenRepository repo;
    private RefreshTokenService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repo = mock(RefreshTokenRepository.class);
        when(repo.save(any(RefreshToken.class))).thenAnswer(i -> i.getArgument(0));
        service = new RefreshTokenService(repo, new AppProperties());
    }

    private RefreshToken stored(String raw, Instant expires, Instant revoked) {
        RefreshToken t = new RefreshToken();
        t.setUserId(userId);
        t.setTokenHash(Hashing.sha256Hex(raw));
        t.setExpiresAt(expires);
        t.setRevokedAt(revoked);
        return t;
    }

    @Test
    void issueStoresOnlyTheHashNeverTheRawToken() {
        String raw = service.issue(userId);
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repo).save(captor.capture());
        assertThat(raw).hasSizeGreaterThan(30);
        assertThat(captor.getValue().getTokenHash()).isEqualTo(Hashing.sha256Hex(raw)).isNotEqualTo(raw);
        assertThat(captor.getValue().getExpiresAt()).isAfter(Instant.now().plus(29, ChronoUnit.DAYS));
    }

    @Test
    void rotateRevokesTheUsedTokenAndIssuesANewOne() {
        String raw = "old-token";
        RefreshToken current = stored(raw, Instant.now().plus(1, ChronoUnit.DAYS), null);
        when(repo.findByTokenHash(Hashing.sha256Hex(raw))).thenReturn(Optional.of(current));

        RefreshTokenService.Rotated r = service.rotate(raw);

        assertThat(current.getRevokedAt()).isNotNull();
        assertThat(r.userId()).isEqualTo(userId);
        assertThat(r.rawToken()).isNotEqualTo(raw);
    }

    @Test
    void reuseOfARotatedTokenRevokesEverySessionOfThatUser() {
        String raw = "stolen-token";
        RefreshToken used = stored(raw, Instant.now().plus(1, ChronoUnit.DAYS), Instant.now().minusSeconds(5));
        when(repo.findByTokenHash(Hashing.sha256Hex(raw))).thenReturn(Optional.of(used));

        assertThatThrownBy(() -> service.rotate(raw)).isInstanceOf(ApiException.class);
        verify(repo).revokeAllForUser(eq(userId), any(Instant.class));
    }

    @Test
    void expiredUnknownAndMissingTokensAreRejected() {
        String raw = "expired";
        when(repo.findByTokenHash(Hashing.sha256Hex(raw))).thenReturn(Optional.of(stored(raw, Instant.now().minusSeconds(1), null)));
        assertThatThrownBy(() -> service.rotate(raw)).isInstanceOf(ApiException.class);
        when(repo.findByTokenHash(Hashing.sha256Hex("unknown"))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.rotate("unknown")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.rotate(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.rotate("  ")).isInstanceOf(ApiException.class);
        verify(repo, never()).revokeAllForUser(any(), any());
    }

    @Test
    void revokeIsIdempotent() {
        String raw = "to-revoke";
        RefreshToken t = stored(raw, Instant.now().plus(1, ChronoUnit.DAYS), null);
        when(repo.findByTokenHash(Hashing.sha256Hex(raw))).thenReturn(Optional.of(t));
        service.revoke(raw);
        Instant first = t.getRevokedAt();
        service.revoke(raw);
        service.revoke(null);
        assertThat(first).isNotNull();
        assertThat(t.getRevokedAt()).isEqualTo(first);
    }
}
