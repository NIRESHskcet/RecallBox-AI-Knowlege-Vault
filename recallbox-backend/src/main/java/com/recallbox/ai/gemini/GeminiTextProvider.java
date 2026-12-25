package com.recallbox.ai.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.recallbox.ai.AiProviderException;
import com.recallbox.ai.AiProviderException.Kind;
import com.recallbox.ai.AiRateLimiter;
import com.recallbox.ai.ModelRole;
import com.recallbox.ai.TextGenerationProvider;
import com.recallbox.config.AppProperties;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Gemini implementation of {@link TextGenerationProvider} using models/{model}:generateContent.
 *
 * Request-shape notes (verified against Google's public docs, see docs/GEMINI-VERIFICATION.md; NOT yet exercised against the live API):
 *  - structured output: generationConfig.responseFormat.text{mimeType,schema} (current docs) or the older
 *    generationConfig.responseMimeType + responseJsonSchema. The style is configurable and the other style is tried once on HTTP 400.
 *  - temperature/topP/topK are deliberately never sent: Gemini 3.x+ docs say they are deprecated/ignored.
 */
@Component
@ConditionalOnProperty(name = "recallbox.ai.provider", havingValue = "gemini")
public class GeminiTextProvider implements TextGenerationProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiTextProvider.class);

    private final GeminiClient client;
    private final AiRateLimiter limiter;
    private final AppProperties.Gemini cfg;
    private final ObjectMapper mapper;
    private final AtomicReference<String> structuredStyle;

    public GeminiTextProvider(GeminiClient client, AiRateLimiter limiter, AppProperties props, ObjectMapper mapper) {
        this.client = client;
        this.limiter = limiter;
        this.cfg = props.getAi().getGemini();
        this.mapper = mapper;
        this.structuredStyle = new AtomicReference<>(normalizeStyle(cfg.getStructuredOutputStyle()));
    }

    @Override
    public boolean isConfigured() { return client.isConfigured(); }

    @Override
    public String modelName(ModelRole role) { return config(role).getModel(); }

    private AppProperties.TextModel config(ModelRole role) {
        return role == ModelRole.SUMMARY ? cfg.getSummary() : cfg.getAssistant();
    }

    @Override
    public Result generate(Request request) {
        AppProperties.TextModel model = config(request.role());
        if (!client.isConfigured()) throw new AiProviderException(Kind.NOT_CONFIGURED, "GEMINI_API_KEY is not configured");
        // Interactive assistant calls must not hang for minutes behind the pacing limiter; background summaries may wait longer.
        Duration maxWait = request.role() == ModelRole.ASSISTANT ? Duration.ofSeconds(20) : Duration.ofMinutes(2);
        limiter.acquire("gemini:" + request.role(), model.getRequestsPerMinute(), maxWait);

        String style = structuredStyle.get();
        try {
            return call(model, request, style);
        } catch (AiProviderException e) {
            if (request.responseSchema() != null && cfg.isStructuredOutputFallback() && e.getKind() == Kind.INVALID_REQUEST) {
                String other = "RESPONSE_FORMAT".equals(style) ? "LEGACY" : "RESPONSE_FORMAT";
                log.warn("Structured-output request rejected with style {}; retrying once with style {}", style, other);
                Result r = call(model, request, other);
                structuredStyle.set(other);   // remember the style the API accepted
                return r;
            }
            throw e;
        }
    }

    private Result call(AppProperties.TextModel model, Request request, String style) {
        ObjectNode body = buildBody(model, request, style);
        JsonNode response = client.post("/models/" + model.getModel() + ":generateContent", body, "generateContent[" + request.role() + "]");
        return parse(response, model.getModel(), request.responseSchema() != null);
    }

    ObjectNode buildBody(AppProperties.TextModel model, Request request, String style) {
        ObjectNode body = mapper.createObjectNode();
        if (request.systemInstruction() != null && !request.systemInstruction().isBlank()) {
            body.putObject("systemInstruction").putArray("parts").addObject().put("text", request.systemInstruction());
        }
        ArrayNode contents = body.putArray("contents");
        for (Turn t : request.turns()) {
            ObjectNode c = contents.addObject();
            c.put("role", t.role());
            c.putArray("parts").addObject().put("text", t.text());
        }
        ObjectNode gen = body.putObject("generationConfig");
        gen.put("maxOutputTokens", model.getMaxOutputTokens());
        String thinking = model.getThinkingLevel();
        if (thinking != null && !thinking.isBlank()) {
            gen.putObject("thinkingConfig").put("thinkingLevel", thinking.toLowerCase(Locale.ROOT));
        }
        if (request.responseSchema() != null) {
            JsonNode schema = mapper.valueToTree(request.responseSchema());
            if ("LEGACY".equals(style)) {
                gen.put("responseMimeType", "application/json");
                gen.set("responseJsonSchema", schema);
            } else {
                ObjectNode text = gen.putObject("responseFormat").putObject("text");
                text.put("mimeType", "application/json");
                text.set("schema", schema);
            }
        }
        return body;
    }

    Result parse(JsonNode response, String model, boolean structured) {
        String blockReason = response.path("promptFeedback").path("blockReason").asText("");
        if (!blockReason.isEmpty()) throw new AiProviderException(Kind.BLOCKED, "Gemini blocked the prompt: " + blockReason);
        JsonNode candidate = response.path("candidates").path(0);
        if (candidate.isMissingNode()) throw new AiProviderException(Kind.BAD_RESPONSE, "Gemini returned no candidates");
        String finish = candidate.path("finishReason").asText("");
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (part.path("thought").asBoolean(false)) continue;   // never surface thought summaries
            if (part.hasNonNull("text")) sb.append(part.get("text").asText());
        }
        String text = sb.toString();
        if (text.isBlank()) {
            Kind kind = finish.contains("SAFETY") || finish.contains("PROHIBITED") || finish.contains("BLOCKLIST") || finish.contains("RECITATION")
                    ? Kind.BLOCKED : Kind.BAD_RESPONSE;
            throw new AiProviderException(kind, "Gemini returned no text (finishReason=" + finish + ")");
        }
        if (structured && "MAX_TOKENS".equals(finish)) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Gemini output was truncated (MAX_TOKENS); raise max-output-tokens");
        }
        JsonNode usage = response.path("usageMetadata");
        Integer in = usage.hasNonNull("promptTokenCount") ? usage.get("promptTokenCount").asInt() : null;
        Integer out = null;
        if (usage.hasNonNull("candidatesTokenCount")) {
            out = usage.get("candidatesTokenCount").asInt() + usage.path("thoughtsTokenCount").asInt(0);
        }
        return new Result(text, model, in, out);
    }

    private static String normalizeStyle(String s) {
        return s != null && s.trim().equalsIgnoreCase("LEGACY") ? "LEGACY" : "RESPONSE_FORMAT";
    }
}
