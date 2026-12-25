package com.recallbox.ai;

import java.util.List;
import java.util.Map;

/**
 * Text generation abstraction. Implement this interface (plus {@link EmbeddingProvider}) to add OpenAI or any other provider;
 * no business code references a vendor class or model name.
 */
public interface TextGenerationProvider {

    /** One conversational turn. role is "user" or "model". */
    record Turn(String role, String text) {
        public static Turn user(String text) { return new Turn("user", text); }
        public static Turn model(String text) { return new Turn("model", text); }
    }

    /**
     * @param responseSchema when non-null the provider must return a JSON document matching this (JSON Schema subset) schema
     */
    record Request(ModelRole role, String systemInstruction, List<Turn> turns, Map<String, Object> responseSchema) { }

    record Result(String text, String modelName, Integer inputTokens, Integer outputTokens) { }

    Result generate(Request request);

    /** Concrete model identifier serving the role (for persistence and diagnostics). */
    String modelName(ModelRole role);

    boolean isConfigured();

    /**
     * Lightweight reachability check for local or remote providers.
     * Defaults to {@link #isConfigured()} so cloud providers do not spend quota on status polls.
     */
    default boolean isReachable() {
        return isConfigured();
    }
}
