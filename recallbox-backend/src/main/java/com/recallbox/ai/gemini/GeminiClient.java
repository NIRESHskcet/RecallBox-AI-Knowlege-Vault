
package com.recallbox.ai.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.ai.AiProviderException;
import com.recallbox.ai.AiProviderException.Kind;
import com.recallbox.config.AppProperties;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(name = "recallbox.ai.provider", havingValue = "gemini")
public class GeminiClient {

    private static final Logger log =
            LoggerFactory.getLogger(GeminiClient.class);

    private static final int MAX_ATTEMPTS = 4;

    private static final Duration MAX_RETRY_DELAY =
            Duration.ofSeconds(30);

    private final RestClient rest;
    private final AppProperties.Gemini cfg;
    private final ObjectMapper mapper;

    public GeminiClient(AppProperties props, ObjectMapper mapper) {

        this.cfg = props.getAi().getGemini();
        this.mapper = mapper;

        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(cfg.getConnectTimeout())
                .build();

        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(http);

        factory.setReadTimeout(cfg.getReadTimeout());

        this.rest = RestClient.builder()
                .baseUrl(cfg.getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    public boolean isConfigured() {
        return cfg.hasApiKey();
    }

    /**
     * POST request with automatic retry for temporary failures.
     */
    public JsonNode post(String path, Object body, String operation) {

        if (!cfg.hasApiKey()) {
            throw new AiProviderException(
                    Kind.NOT_CONFIGURED,
                    "GEMINI_API_KEY is not configured"
            );
        }

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {

            try {

                return executePost(path, body, operation);

            } catch (AiProviderException e) {

                // Do not retry permanent errors.
                if (!e.isRetryable() || attempt == MAX_ATTEMPTS) {
                    throw e;
                }

                Duration delay = getRetryDelay(e, attempt);

                log.warn(
                        "Gemini {} failed. Retry attempt {}/{} after {} ms",
                        operation,
                        attempt,
                        MAX_ATTEMPTS - 1,
                        delay.toMillis()
                );

                waitBeforeRetry(delay, e);
            }
        }

        throw new AiProviderException(
                Kind.TRANSIENT,
                "Gemini " + operation + " failed after retries"
        );
    }

    /**
     * Executes one actual Gemini HTTP request.
     */
    private JsonNode executePost(
            String path,
            Object body,
            String operation) {

        try {

            return rest.post()
                    .uri(path)
                    .header("x-goog-api-key", cfg.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .onStatus(
                            status -> status.isError(),
                            (request, response) -> {

                                String payload = new String(
                                        response.getBody().readAllBytes(),
                                        StandardCharsets.UTF_8
                                );

                                throw map(
                                        response.getStatusCode().value(),
                                        payload,
                                        operation
                                );
                            }
                    )
                    .body(JsonNode.class);

        } catch (AiProviderException e) {

            throw e;

        } catch (ResourceAccessException e) {

            throw new AiProviderException(
                    Kind.TRANSIENT,
                    "Gemini " + operation +
                            " failed: network error or timeout",
                    null,
                    e
            );

        } catch (RuntimeException e) {

            throw new AiProviderException(
                    Kind.BAD_RESPONSE,
                    "Gemini " + operation +
                            " returned an unreadable response",
                    null,
                    e
            );
        }
    }

    /**
     * Determines retry delay.
     * Uses Gemini RetryInfo when available.
     * Otherwise uses exponential backoff: 1s, 2s, 4s.
     */
    private Duration getRetryDelay(
            AiProviderException exception,
            int attempt) {

        Duration retryAfter = exception.getRetryAfter();

        Duration delay;

        if (retryAfter != null && !retryAfter.isNegative()) {

            delay = retryAfter;

        } else {

            long seconds = 1L << (attempt - 1);
            delay = Duration.ofSeconds(seconds);
        }

        // Prevent excessively long waits.
        if (delay.compareTo(MAX_RETRY_DELAY) > 0) {
            delay = MAX_RETRY_DELAY;
        }

        return delay;
    }

    /**
     * Waits before sending the next request.
     */
    private void waitBeforeRetry(
            Duration delay,
            AiProviderException originalException) {

        try {

            Thread.sleep(delay.toMillis());

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            throw originalException;
        }
    }

    /**
     * Maps Gemini HTTP errors to provider-neutral exceptions.
     */
    AiProviderException map(
            int status,
            String payload,
            String operation) {

        String message = "HTTP " + status;

        Duration retryAfter = null;

        try {

            JsonNode root = mapper.readTree(payload);
            JsonNode err = root.path("error");

            if (err.hasNonNull("message")) {
                message = err.get("message").asText();
            }

            String apiStatus = err.path("status").asText("");

            if (!apiStatus.isEmpty()) {
                message = apiStatus + ": " + message;
            }

            for (JsonNode d : err.path("details")) {

                if (d.path("@type")
                        .asText("")
                        .endsWith("RetryInfo")) {

                    retryAfter = parseDelay(
                            d.path("retryDelay").asText("")
                    );
                }
            }

        } catch (IOException | RuntimeException ignored) {
            // Keep status-only message for non-JSON responses.
        }

        if (message.length() > 300) {
            message = message.substring(0, 300);
        }

        log.warn(
                "Gemini {} failed: HTTP {} ({})",
                operation,
                status,
                message
        );

        String full =
                "Gemini " + operation + " failed: " + message;

        if (status == 429) {
            return new AiProviderException(
                    Kind.RATE_LIMITED,
                    full,
                    retryAfter,
                    null
            );
        }

        if (status == 401 || status == 403) {
            return new AiProviderException(
                    Kind.AUTH,
                    full,
                    null,
                    null
            );
        }

        if (status >= 500) {
            return new AiProviderException(
                    Kind.TRANSIENT,
                    full,
                    retryAfter,
                    null
            );
        }

        return new AiProviderException(
                Kind.INVALID_REQUEST,
                full,
                null,
                null
        );
    }

    /**
     * Parses protobuf durations such as "36s" or "1.5s".
     */
    static Duration parseDelay(String s) {

        if (s == null || !s.endsWith("s")) {
            return null;
        }

        try {

            double seconds = Double.parseDouble(
                    s.substring(0, s.length() - 1)
            );

            if (!Double.isFinite(seconds) || seconds < 0) {
                return null;
            }

            return Duration.ofMillis(
                    (long) (seconds * 1000)
            );

        } catch (NumberFormatException e) {

            return null;
        }
    }
}
