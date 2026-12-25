package com.recallbox.service;

import com.recallbox.ai.AiProviderException;
import com.recallbox.exception.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Translates provider failures on interactive requests into the documented 502/503 error responses (details stay in the logs). */
public final class AiErrors {

    private AiErrors() { }

    public static ApiException toApi(AiProviderException e) {
        return switch (e.getKind()) {
            case NOT_CONFIGURED -> ApiException.unavailable("AI features are not configured on this server.");
            case RATE_LIMITED -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "The AI service is busy right now. Please try again shortly.", List.of(), null,
                    e.getRetryAfter() == null ? 30L : Math.max(1L, e.getRetryAfter().toSeconds()));
            case TRANSIENT -> ApiException.upstream("The AI service is temporarily unavailable. Please try again.");
            case BLOCKED -> ApiException.upstream("The AI service declined to answer this request.");
            case AUTH, INVALID_REQUEST, BAD_RESPONSE -> ApiException.upstream("The AI service could not process this request.");
        };
    }
}
