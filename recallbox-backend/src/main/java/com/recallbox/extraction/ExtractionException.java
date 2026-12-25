package com.recallbox.extraction;

/** Extraction failure. {@code retryable=false} means the URL itself is the problem (404, blocked, unsupported type). */
public class ExtractionException extends RuntimeException {

    private final boolean retryable;

    public ExtractionException(boolean retryable, String message) { super(message); this.retryable = retryable; }

    public ExtractionException(boolean retryable, String message, Throwable cause) { super(message, cause); this.retryable = retryable; }

    public boolean isRetryable() { return retryable; }
}
