package com.recallbox.ai;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Client-side pacing so background jobs stay under the provider's per-minute quota (free-tier limits are low and change without notice,
 * so the rates are configuration). Each bucket spaces calls by 60s / rpm. If the wait would exceed maxWait the call fails fast with RATE_LIMITED.
 */
@Component
public class AiRateLimiter {

    private final Map<String, long[]> nextFree = new ConcurrentHashMap<>();

    public void acquire(String bucket, int requestsPerMinute, Duration maxWait) {
        long interval = 60_000L / Math.max(1, requestsPerMinute);
        long[] slot = nextFree.computeIfAbsent(bucket, k -> new long[] {0L});
        long waitMs;
        synchronized (slot) {
            long now = System.currentTimeMillis();
            long start = Math.max(now, slot[0]);
            waitMs = start - now;
            if (waitMs > maxWait.toMillis()) {
                throw new AiProviderException(AiProviderException.Kind.RATE_LIMITED,
                        "Local AI rate limit reached for " + bucket + " (" + requestsPerMinute + "/min)", Duration.ofMillis(waitMs), null);
            }
            slot[0] = start + interval;
        }
        if (waitMs > 0) {
            try {
                Thread.sleep(waitMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AiProviderException(AiProviderException.Kind.TRANSIENT, "Interrupted while waiting for the AI rate limiter", null, e);
            }
        }
    }
}
