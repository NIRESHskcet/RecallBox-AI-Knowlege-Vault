package com.recallbox.ai;

import java.time.Duration;

/** Provider-neutral AI failure, so business logic never depends on a vendor's error model. */
public class AiProviderException extends RuntimeException {

    public enum Kind {
        /** No API key configured. */ NOT_CONFIGURED,
        /** Quota / rate limit (HTTP 429). */ RATE_LIMITED,
        /** Network failure or 5xx: worth retrying. */ TRANSIENT,
        /** The provider rejected the request (HTTP 400/404): retrying the same call will not help. */ INVALID_REQUEST,
        /** Bad or missing credentials (HTTP 401/403). */ AUTH,
        /** The provider refused to answer (safety / policy). */ BLOCKED,
        /** The response could not be parsed or was truncated. */ BAD_RESPONSE
    }

    private final Kind kind;
    private final Duration retryAfter;

    public AiProviderException(Kind kind, String message) { this(kind, message, null, null); }

    public AiProviderException(Kind kind, String message, Duration retryAfter, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.retryAfter = retryAfter;
    }

    public Kind getKind() { return kind; }
    public Duration getRetryAfter() { return retryAfter; }

    public boolean isRetryable() {
        return kind == Kind.RATE_LIMITED || kind == Kind.TRANSIENT;
    }
}
