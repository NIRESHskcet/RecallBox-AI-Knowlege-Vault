package com.recallbox.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class SlidingWindowRateLimiterTest {

    @Test
    void allowsUpToTheLimitThenReportsRetryAfterPerKey() {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter();
        for (int i = 0; i < 3; i++) assertThat(limiter.tryAcquire("user-a", 3, Duration.ofMinutes(1))).isZero();
        long retry = limiter.tryAcquire("user-a", 3, Duration.ofMinutes(1));
        assertThat(retry).isBetween(1L, 60L);
        assertThat(limiter.tryAcquire("user-b", 3, Duration.ofMinutes(1))).isZero();   // independent per key
    }

    @Test
    void windowSlides() throws Exception {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter();
        assertThat(limiter.tryAcquire("k", 1, Duration.ofMillis(100))).isZero();
        assertThat(limiter.tryAcquire("k", 1, Duration.ofMillis(100))).isPositive();
        Thread.sleep(150);
        assertThat(limiter.tryAcquire("k", 1, Duration.ofMillis(100))).isZero();
    }
}
