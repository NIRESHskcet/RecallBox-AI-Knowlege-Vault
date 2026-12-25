package com.recallbox.ai.ollama;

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
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Local Ollama implementation of {@link TextGenerationProvider} using {@code POST /api/chat}.
 * Defaults to {@code qwen3.5:4b}.
 */
@Component
@ConditionalOnProperty(name = "recallbox.ai.provider", havingValue = "ollama", matchIfMissing = true)
public class OllamaTextProvider implements TextGenerationProvider {

    private static final Pattern THINK_BLOCK = Pattern.compile("(?s)<think>.*?</think>");

    private final OllamaClient client;
    private final AiRateLimiter limiter;
    private final AppProperties.Ollama cfg;
    private final ObjectMapper mapper;

    public OllamaTextProvider(OllamaClient client, AiRateLimiter limiter, AppProperties props, ObjectMapper mapper) {
        this.client = client;
        this.limiter = limiter;
        this.cfg = props.getAi().getOllama();
        this.mapper = mapper;
    }

    @Override
    public boolean isConfigured() {
        return client.isConfigured();
    }

    @Override
    public boolean isReachable() {
        return client.isReachable();
    }

    @Override
    public String modelName(ModelRole role) {
        return config(role).getModel();
    }

    private AppProperties.TextModel config(ModelRole role) {
        return role == ModelRole.SUMMARY ? cfg.getSummary() : cfg.getAssistant();
    }

    @Override
    public Result generate(Request request) {
        AppProperties.TextModel model = config(request.role());
        if (!client.isConfigured()) {
            throw new AiProviderException(Kind.NOT_CONFIGURED, "OLLAMA_BASE_URL is not configured");
        }
        Duration maxWait = request.role() == ModelRole.ASSISTANT ? Duration.ofSeconds(15) : Duration.ofMinutes(2);
        limiter.acquire("ollama:" + request.role(), model.getRequestsPerMinute(), maxWait);

        ObjectNode body = buildBody(model, request);
        JsonNode response = client.post("/api/chat", body, "chat[" + request.role() + "]");
        return parse(response, model.getModel(), request.responseSchema() != null);
    }

    ObjectNode buildBody(AppProperties.TextModel model, Request request) {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", model.getModel());
        body.put("stream", false);
        body.put("think", false);

        ArrayNode messages = body.putArray("messages");
        if (request.systemInstruction() != null && !request.systemInstruction().isBlank()) {
            ObjectNode sys = messages.addObject();
            sys.put("role", "system");
            sys.put("content", request.systemInstruction());
        }
        for (Turn t : request.turns()) {
            ObjectNode msg = messages.addObject();
            String role = "model".equalsIgnoreCase(t.role()) ? "assistant" : t.role();
            msg.put("role", role);
            msg.put("content", t.text());
        }

        if (model.getMaxOutputTokens() > 0) {
            body.putObject("options").put("num_predict", model.getMaxOutputTokens());
        }
        if (request.responseSchema() != null) {
            body.set("format", mapper.valueToTree(request.responseSchema()));
        }
        return body;
    }

    Result parse(JsonNode response, String requestedModel, boolean structured) {
        if (response == null || response.isMissingNode()) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Ollama returned an empty response");
        }
        if (response.hasNonNull("error")) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Ollama returned an error: " + response.get("error").asText());
        }
        String raw = response.path("message").path("content").asText("");
        String text = stripThinkBlocks(raw).trim();
        String doneReason = response.path("done_reason").asText("");
        if (text.isEmpty()) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Ollama returned no text (done_reason=" + doneReason + ")");
        }
        if (structured && "length".equalsIgnoreCase(doneReason)) {
            throw new AiProviderException(Kind.BAD_RESPONSE, "Ollama output was truncated (done_reason=length); raise max-output-tokens");
        }
        String model = response.hasNonNull("model") && !response.get("model").asText().isBlank()
                ? response.get("model").asText()
                : requestedModel;
        Integer inTokens = response.hasNonNull("prompt_eval_count") ? response.get("prompt_eval_count").asInt() : null;
        Integer outTokens = response.hasNonNull("eval_count") ? response.get("eval_count").asInt() : null;
        return new Result(text, model, inTokens, outTokens);
    }

    private static String stripThinkBlocks(String s) {
        return THINK_BLOCK.matcher(s).replaceAll("");
    }
}
