package com.recallbox.ai.ollama;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.ai.AiProviderException;
import com.recallbox.ai.AiProviderException.Kind;
import com.recallbox.config.AppProperties;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * HTTP client for a local Ollama server ({@code /api/chat}, {@code /api/embeddings}, and {@code /api/tags} for reachability).
 */
@Component
@ConditionalOnProperty(name = "recallbox.ai.provider", havingValue = "ollama", matchIfMissing = true)
public class OllamaClient {

    private static final Logger log = LoggerFactory.getLogger(OllamaClient.class);

    private final RestClient rest;
    private final RestClient healthRest;
    private final AppProperties.Ollama cfg;
    private final ObjectMapper mapper;
    private final String baseUrl;

    public OllamaClient(AppProperties props, ObjectMapper mapper) {
        this.cfg = props.getAi().getOllama();
        this.mapper = mapper;
        this.baseUrl = normalizeBaseUrl(cfg.getBaseUrl());

        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(cfg.getConnectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(cfg.getReadTimeout());

        this.rest = RestClient.builder()
                .baseUrl(this.baseUrl)
                .requestFactory(factory)
                .build();

        HttpClient healthHttp = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(cfg.getHealthTimeout())
                .build();
        JdkClientHttpRequestFactory healthFactory = new JdkClientHttpRequestFactory(healthHttp);
        healthFactory.setReadTimeout(cfg.getHealthTimeout());

        this.healthRest = RestClient.builder()
                .baseUrl(this.baseUrl)
                .requestFactory(healthFactory)
                .build();
    }

    public boolean isConfigured() {
        return !baseUrl.isEmpty();
    }

    /** Lightweight reachability probe using {@code GET /api/tags} with a short timeout. Never throws. */
    public boolean isReachable() {
        if (!isConfigured()) {
            return false;
        }
        try {
            healthRest.get()
                    .uri("/api/tags")
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RuntimeException e) {
            log.debug("Ollama reachability check failed at {}: {}", baseUrl, e.getMessage());
            return false;
        }
    }

    public JsonNode post(String path, Object body, String operation) {
        if (!isConfigured()) {
            throw new AiProviderException(Kind.NOT_CONFIGURED, "OLLAMA_BASE_URL is not configured");
        }
        try {
            return rest.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .onStatus(
                            status -> status.isError(),
                            (request, response) -> {
                                String payload = new String(
                                        response.getBody().readAllBytes(),
                                        StandardCharsets.UTF_8);
                                throw map(response.getStatusCode().value(), payload, operation);
                            })
                    .body(JsonNode.class);
        } catch (AiProviderException e) {
            throw e;
        } catch (ResourceAccessException e) {
            log.warn("Ollama {} could not reach {}: {}", operation, baseUrl, e.getMessage());
            throw new AiProviderException(
                    Kind.TRANSIENT,
                    "Ollama is not reachable at " + baseUrl + " (" + operation + ")",
                    null,
                    e);
        } catch (RuntimeException e) {
            throw new AiProviderException(
                    Kind.BAD_RESPONSE,
                    "Ollama " + operation + " returned an unreadable response",
                    null,
                    e);
        }
    }

    AiProviderException map(int status, String payload, String operation) {
        String message = "HTTP " + status;
        try {
            JsonNode root = mapper.readTree(payload);
            if (root.hasNonNull("error")) {
                message = root.get("error").asText();
            }
        } catch (IOException | RuntimeException ignored) {
            // Keep HTTP status fallback for non-JSON error bodies.
        }
        if (message.length() > 300) {
            message = message.substring(0, 300);
        }
        log.warn("Ollama {} failed: HTTP {} ({})", operation, status, message);
        String full = "Ollama " + operation + " failed: " + message;

        if (status == 429) {
            return new AiProviderException(Kind.RATE_LIMITED, full);
        }
        if (status == 401 || status == 403) {
            return new AiProviderException(Kind.AUTH, full);
        }
        if (status >= 500) {
            return new AiProviderException(Kind.TRANSIENT, full);
        }
        return new AiProviderException(Kind.INVALID_REQUEST, full);
    }

    private static String normalizeBaseUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
