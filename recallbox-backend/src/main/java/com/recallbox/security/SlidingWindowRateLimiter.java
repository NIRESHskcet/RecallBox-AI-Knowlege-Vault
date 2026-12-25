package com.recallbox.security;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** In-memory per-key sliding window. Per-instance only: use a shared store (e.g. Redis) if you scale horizontally. */
@Component
public class SlidingWindowRateLimiter {

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    /** @return 0 when the call is allowed (and recorded); otherwise the number of seconds to wait. */
    public long tryAcquire(String key, int limit, Duration window) {
        long now = System.currentTimeMillis();
        long windowMs = window.toMillis();
        Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() >= windowMs) q.pollFirst();
            if (q.size() >= limit) {
                long retryMs = windowMs - (now - q.peekFirst());
                return Math.max(1, (retryMs + 999) / 1000);
            }
            q.addLast(now);
            return 0;
        }
    }

    @Scheduled(fixedDelay = 300_000)
    void evictIdle() {
        long now = System.currentTimeMillis();
        hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                return e.getValue().isEmpty() || now - e.getValue().peekLast() > 120_000;
            }
        });
    }
}
