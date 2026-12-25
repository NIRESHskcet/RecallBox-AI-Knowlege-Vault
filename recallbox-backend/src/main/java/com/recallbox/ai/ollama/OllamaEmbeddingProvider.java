package com.recallbox.ai.ollama;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.recallbox.ai.AiProviderException;
import com.recallbox.ai.AiProviderException.Kind;
import com.recallbox.ai.AiRateLimiter;
import com.recallbox.ai.EmbeddingMath;
import com.recallbox.ai.EmbeddingProvider;
import com.recallbox.config.AppProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Local Ollama implementation of {@link EmbeddingProvider} using {@code POST /api/embeddings}.
 * Defaults to {@code nomic-embed-text} (768 dimensions). Every returned vector is validated and L2-normalized.
 */
@Component
@ConditionalOnProperty(name = "recallbox.ai.provider", havingValue = "ollama", matchIfMissing = true)
public class OllamaEmbeddingProvider implements EmbeddingProvider {

    private final OllamaClient client;
    private final AiRateLimiter limiter;
    private final AppProperties.Ollama cfg;
    private final ObjectMapper mapper;

    public OllamaEmbeddingProvider(OllamaClient client, AiRateLimiter limiter, AppProperties props, ObjectMapper mapper) {
        this.client = client;
        this.limiter = limiter;
        this.cfg = props.getAi().getOllama();
        this.mapper = mapper;
    }

    @Override
    public String modelName() {
        return cfg.getEmbedding().getModel();
    }

    @Override
    public int dimensions() {
        return cfg.getEmbedding().getDimensions();
    }

    @Override
    public boolean isConfigured() {
        return client.isConfigured();
    }

    @Override
    public float[] embedQuery(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Cannot embed empty text");
        }
        return embedSingle(text, Duration.ofSeconds(15));
    }

    @Override
    public List<float[]> embedDocuments(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        for (String text : texts) {
            if (text == null || text.isBlank()) {
                throw new IllegalArgumentException("Cannot embed empty text");
            }
        }
        List<float[]> out = new ArrayList<>(texts.size());
        for (String text : texts) {
            out.add(embedSingle(text, Duration.ofMinutes(2)));
        }
        return out;
    }

    private float[] embedSingle(String text, Duration maxWait) {
        if (!client.isConfigured()) {
            throw new AiProviderException(Kind.NOT_CONFIGURED, "OLLAMA_BASE_URL is not configured");
        }
        limiter.acquire("ollama:embedding", cfg.getEmbedding().getRequestsPerMinute(), maxWait);
        ObjectNode body = mapper.createObjectNode();
        body.put("model", modelName());
        body.put("prompt", text);
        JsonNode response = client.post("/api/embeddings", body, "embeddings");
        return validate(values(response));
    }

    private static float[] values(JsonNode response) {
        if (response == null || response.isMissingNode()) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Ollama returned an empty embedding response");
        }
        JsonNode v = response.path("embedding");
        if (!v.isArray() || v.isEmpty()) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Ollama returned an embedding without values");
        }
        float[] out = new float[v.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = (float) v.get(i).asDouble();
        }
        return out;
    }

    private float[] validate(float[] raw) {
        if (raw.length != dimensions()) {
            throw new AiProviderException(
                    Kind.BAD_RESPONSE,
                    "Ollama returned a " + raw.length + "-dimensional embedding but "
                            + dimensions() + " dimensions are configured (model " + modelName() + ")");
        }
        try {
            return EmbeddingMath.l2Normalize(raw);
        } catch (IllegalArgumentException e) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Unusable embedding: " + e.getMessage(), null, e);
        }
    }
}
