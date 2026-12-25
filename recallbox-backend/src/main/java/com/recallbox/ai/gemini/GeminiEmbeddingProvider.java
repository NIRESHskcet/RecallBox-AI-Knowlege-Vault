package com.recallbox.ai.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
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
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Gemini embeddings via models/{model}:embedContent and :batchEmbedContents.
 *  - outputDimensionality = configured dimensions (default 1536, a size Google recommends for gemini-embedding-001);
 *  - every vector is L2-normalized here (Google only pre-normalizes the full 3072-dim output);
 *  - task types RETRIEVAL_DOCUMENT / RETRIEVAL_QUERY;
 *  - request style EMBED_CONTENT_CONFIG (current docs) with automatic one-time fallback to the deprecated top-level fields.
 */
@Component
@ConditionalOnProperty(name = "recallbox.ai.provider", havingValue = "gemini")
public class GeminiEmbeddingProvider implements EmbeddingProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiEmbeddingProvider.class);

    private final GeminiClient client;
    private final AiRateLimiter limiter;
    private final AppProperties.Gemini cfg;
    private final ObjectMapper mapper;
    private final AtomicReference<String> style;

    public GeminiEmbeddingProvider(GeminiClient client, AiRateLimiter limiter, AppProperties props, ObjectMapper mapper) {
        this.client = client;
        this.limiter = limiter;
        this.cfg = props.getAi().getGemini();
        this.mapper = mapper;
        this.style = new AtomicReference<>("LEGACY_TOP_LEVEL".equalsIgnoreCase(cfg.getEmbeddingRequestStyle()) ? "LEGACY_TOP_LEVEL" : "EMBED_CONTENT_CONFIG");
    }

    @Override public String modelName() { return cfg.getEmbedding().getModel(); }
    @Override public int dimensions() { return cfg.getEmbedding().getDimensions(); }
    @Override public boolean isConfigured() { return client.isConfigured(); }

    @Override
    public float[] embedQuery(String text) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("Cannot embed empty text");
        limiter.acquire("gemini:embedding", cfg.getEmbedding().getRequestsPerMinute(), Duration.ofSeconds(20));
        return withStyleFallback(s -> {
            JsonNode r = client.post("/models/" + modelName() + ":embedContent", singleRequest(text, "RETRIEVAL_QUERY", s), "embedContent");
            return validate(values(r.path("embedding")));
        });
    }

    @Override
    public List<float[]> embedDocuments(List<String> texts) {
        List<float[]> out = new ArrayList<>(texts.size());
        int batch = Math.max(1, Math.min(100, cfg.getEmbedding().getBatchSize()));   // API accepts at most 100 requests per batch
        for (int from = 0; from < texts.size(); from += batch) {
            List<String> slice = texts.subList(from, Math.min(texts.size(), from + batch));
            limiter.acquire("gemini:embedding", cfg.getEmbedding().getRequestsPerMinute(), Duration.ofMinutes(2));
            out.addAll(withStyleFallback(s -> {
                ObjectNode body = mapper.createObjectNode();
                ArrayNode requests = body.putArray("requests");
                for (String t : slice) requests.add(singleRequest(t, "RETRIEVAL_DOCUMENT", s));
                JsonNode r = client.post("/models/" + modelName() + ":batchEmbedContents", body, "batchEmbedContents");
                JsonNode embeddings = r.path("embeddings");
                if (!embeddings.isArray() || embeddings.size() != slice.size()) {
                    throw new AiProviderException(Kind.BAD_RESPONSE, "Gemini returned " + embeddings.size() + " embeddings for " + slice.size() + " inputs");
                }
                List<float[]> vectors = new ArrayList<>(slice.size());
                for (JsonNode e : embeddings) vectors.add(validate(values(e)));
                return vectors;
            }));
        }
        return out;
    }

    ObjectNode singleRequest(String text, String taskType, String requestStyle) {
        ObjectNode req = mapper.createObjectNode();
        req.put("model", "models/" + modelName());
        req.putObject("content").putArray("parts").addObject().put("text", text);
        if ("LEGACY_TOP_LEVEL".equals(requestStyle)) {
            req.put("taskType", taskType);
            req.put("outputDimensionality", dimensions());
        } else {
            ObjectNode c = req.putObject("embedContentConfig");
            c.put("taskType", taskType);
            c.put("outputDimensionality", dimensions());
        }
        return req;
    }

    private interface Call<T> { T run(String requestStyle); }

    private <T> T withStyleFallback(Call<T> call) {
        String current = style.get();
        try {
            return call.run(current);
        } catch (AiProviderException e) {
            if (e.getKind() != Kind.INVALID_REQUEST) throw e;
            String other = "EMBED_CONTENT_CONFIG".equals(current) ? "LEGACY_TOP_LEVEL" : "EMBED_CONTENT_CONFIG";
            log.warn("Embedding request rejected with style {}; retrying once with style {}", current, other);
            T result = call.run(other);
            style.set(other);
            return result;
        }
    }

    private static float[] values(JsonNode embedding) {
        JsonNode v = embedding.path("values");
        if (!v.isArray() || v.isEmpty()) throw new AiProviderException(Kind.BAD_RESPONSE, "Gemini returned an embedding without values");
        float[] out = new float[v.size()];
        for (int i = 0; i < out.length; i++) out[i] = (float) v.get(i).asDouble();
        return out;
    }

    /** Enforces the configured dimension (a mismatch means the model/dimension configuration is wrong) and normalizes. */
    private float[] validate(float[] raw) {
        if (raw.length != dimensions()) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Gemini returned a " + raw.length + "-dimensional embedding but "
                    + dimensions() + " dimensions are configured (model " + modelName() + ")");
        }
        try {
            return EmbeddingMath.l2Normalize(raw);
        } catch (IllegalArgumentException e) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Unusable embedding: " + e.getMessage(), null, e);
        }
    }
}
