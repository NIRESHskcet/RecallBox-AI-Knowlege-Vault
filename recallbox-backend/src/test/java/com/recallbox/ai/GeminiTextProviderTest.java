package com.recallbox.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.ai.gemini.GeminiClient;
import com.recallbox.ai.gemini.GeminiTextProvider;
import com.recallbox.config.AppProperties;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GeminiTextProviderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String OK = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"summary\\\":[\\\"a\\\",\\\"b\\\",\\\"c\\\"],\\\"tags\\\":[\\\"x\\\"]}\"}]},\"finishReason\":\"STOP\"}],"
            + "\"usageMetadata\":{\"promptTokenCount\":120,\"candidatesTokenCount\":30,\"thoughtsTokenCount\":5}}";
    private static final Map<String, Object> SCHEMA = Map.of("type", "object", "properties", Map.of("summary", Map.of("type", "array")));

    private AppProperties props(FakeGeminiServer server) {
        AppProperties p = new AppProperties();
        p.getAi().getGemini().setBaseUrl(server.baseUrl());
        p.getAi().getGemini().setApiKey("test-key");
        p.getAi().getGemini().getSummary().setRequestsPerMinute(60_000);
        p.getAi().getGemini().getAssistant().setRequestsPerMinute(60_000);
        return p;
    }

    private GeminiTextProvider provider(AppProperties p) {
        return new GeminiTextProvider(new GeminiClient(p, MAPPER), new AiRateLimiter(), p, MAPPER);
    }

    private TextGenerationProvider.Request structured() {
        return new TextGenerationProvider.Request(ModelRole.SUMMARY, "system text", List.of(TextGenerationProvider.Turn.user("hello")), SCHEMA);
    }

    private TextGenerationProvider.Request plain() {
        return new TextGenerationProvider.Request(ModelRole.ASSISTANT, null, List.of(TextGenerationProvider.Turn.user("q")), null);
    }

    @Test
    void sendsConfiguredModelApiKeyHeaderAndStructuredOutputInCurrentDocsShape() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, OK)) {
            AppProperties p = props(server);
            TextGenerationProvider.Result r = provider(p).generate(structured());

            assertThat(server.requests()).hasSize(1);
            FakeGeminiServer.Recorded req = server.requests().get(0);
            assertThat(req.path()).isEqualTo("/v1beta/models/" + p.getAi().getGemini().getSummary().getModel() + ":generateContent");
            assertThat(req.apiKey()).isEqualTo("test-key");
            JsonNode body = MAPPER.readTree(req.body());
            assertThat(body.at("/systemInstruction/parts/0/text").asText()).isEqualTo("system text");
            assertThat(body.at("/contents/0/role").asText()).isEqualTo("user");
            assertThat(body.at("/contents/0/parts/0/text").asText()).isEqualTo("hello");
            assertThat(body.at("/generationConfig/responseFormat/text/mimeType").asText()).isEqualTo("application/json");
            assertThat(body.at("/generationConfig/responseFormat/text/schema/type").asText()).isEqualTo("object");
            assertThat(body.at("/generationConfig/maxOutputTokens").asInt()).isEqualTo(4096);
            // sampling parameters are deliberately never sent (deprecated/ignored on Gemini 3.x+)
            assertThat(body.at("/generationConfig").has("temperature")).isFalse();
            assertThat(body.at("/generationConfig").has("topP")).isFalse();
            assertThat(body.at("/generationConfig").has("thinkingConfig")).isFalse();

            assertThat(r.modelName()).isEqualTo("gemini-3.5-flash-lite");
            assertThat(r.inputTokens()).isEqualTo(120);
            assertThat(r.outputTokens()).isEqualTo(35);   // candidates + thoughts
            assertThat(r.text()).contains("summary");
        }
    }

    @Test
    void modelNamesComeFromConfigurationPerRole() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, OK)) {
            AppProperties p = props(server);
            p.getAi().getGemini().getAssistant().setModel("my-custom-model");
            GeminiTextProvider provider = provider(p);
            assertThat(provider.modelName(ModelRole.ASSISTANT)).isEqualTo("my-custom-model");
            assertThat(provider.modelName(ModelRole.SUMMARY)).isEqualTo("gemini-3.5-flash-lite");
            provider.generate(plain());
            assertThat(server.requests().get(0).path()).endsWith("/models/my-custom-model:generateContent");
            JsonNode body = MAPPER.readTree(server.requests().get(0).body());
            assertThat(body.has("systemInstruction")).isFalse();
            assertThat(body.at("/generationConfig").has("responseFormat")).isFalse();
        }
    }

    @Test
    void optionalThinkingLevelIsSentWhenConfigured() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, OK)) {
            AppProperties p = props(server);
            p.getAi().getGemini().getSummary().setThinkingLevel("LOW");
            provider(p).generate(structured());
            JsonNode body = MAPPER.readTree(server.requests().get(0).body());
            assertThat(body.at("/generationConfig/thinkingConfig/thinkingLevel").asText()).isEqualTo("low");
        }
    }

    @Test
    void fallsBackToLegacyStructuredOutputStyleOnceWhenTheApiRejectsTheFirst() throws Exception {
        String reject = "{\"error\":{\"code\":400,\"message\":\"Unknown name responseFormat\",\"status\":\"INVALID_ARGUMENT\"}}";
        try (FakeGeminiServer server = new FakeGeminiServer().reply(400, reject).reply(200, OK)) {
            provider(props(server)).generate(structured());
            assertThat(server.requests()).hasSize(2);
            JsonNode second = MAPPER.readTree(server.requests().get(1).body());
            assertThat(second.at("/generationConfig/responseMimeType").asText()).isEqualTo("application/json");
            assertThat(second.at("/generationConfig/responseJsonSchema/type").asText()).isEqualTo("object");
            assertThat(second.at("/generationConfig").has("responseFormat")).isFalse();
        }
    }

    @Test
    void rememberedStyleIsUsedForLaterCalls() throws Exception {
        String reject = "{\"error\":{\"code\":400,\"message\":\"bad\",\"status\":\"INVALID_ARGUMENT\"}}";
        try (FakeGeminiServer server = new FakeGeminiServer().reply(400, reject).reply(200, OK).reply(200, OK)) {
            GeminiTextProvider provider = provider(props(server));
            provider.generate(structured());
            provider.generate(structured());
            JsonNode third = MAPPER.readTree(server.requests().get(2).body());
            assertThat(third.at("/generationConfig").has("responseMimeType")).isTrue();
        }
    }

    @Test
    void mapsRateLimitWithRetryDelay() throws Exception {
        String body = "{\"error\":{\"code\":429,\"message\":\"Quota exceeded\",\"status\":\"RESOURCE_EXHAUSTED\","
                + "\"details\":[{\"@type\":\"type.googleapis.com/google.rpc.RetryInfo\",\"retryDelay\":\"36s\"}]}}";
        try (FakeGeminiServer server = new FakeGeminiServer().reply(429, body)) {
            assertThatThrownBy(() -> provider(props(server)).generate(structured()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> {
                        assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.RATE_LIMITED);
                        assertThat(e.isRetryable()).isTrue();
                        assertThat(e.getRetryAfter().toSeconds()).isEqualTo(36);
                    });
        }
    }

    @Test
    void mapsAuthServerAndInvalidErrors() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(403, "{\"error\":{\"message\":\"API key not valid\"}}")) {
            assertThatThrownBy(() -> provider(props(server)).generate(plain()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.AUTH));
        }
        try (FakeGeminiServer server = new FakeGeminiServer().reply(503, "{\"error\":{\"message\":\"overloaded\"}}")) {
            assertThatThrownBy(() -> provider(props(server)).generate(plain()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> {
                        assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.TRANSIENT);
                        assertThat(e.isRetryable()).isTrue();
                    });
        }
        try (FakeGeminiServer server = new FakeGeminiServer().reply(404, "{\"error\":{\"message\":\"model not found\"}}")) {
            assertThatThrownBy(() -> provider(props(server)).generate(plain()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> {
                        assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.INVALID_REQUEST);
                        assertThat(e.isRetryable()).isFalse();
                    });
        }
    }

    @Test
    void detectsBlockedTruncatedAndEmptyResponses() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}")) {
            assertThatThrownBy(() -> provider(props(server)).generate(structured()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BLOCKED));
        }
        String truncated = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"summary\\\":[\"}]},\"finishReason\":\"MAX_TOKENS\"}]}";
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, truncated)) {
            assertThatThrownBy(() -> provider(props(server)).generate(structured()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BAD_RESPONSE));
        }
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, "{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}")) {
            assertThatThrownBy(() -> provider(props(server)).generate(structured()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BLOCKED));
        }
    }

    @Test
    void ignoresThoughtParts() throws Exception {
        String body = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"internal reasoning\",\"thought\":true},{\"text\":\"final answer\"}]},\"finishReason\":\"STOP\"}]}";
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, body)) {
            assertThat(provider(props(server)).generate(plain()).text()).isEqualTo("final answer");
        }
    }

    @Test
    void failsClearlyWithoutAnApiKeyAndMakesNoRequest() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer()) {
            AppProperties p = props(server);
            p.getAi().getGemini().setApiKey("");
            GeminiTextProvider provider = provider(p);
            assertThat(provider.isConfigured()).isFalse();
            assertThatThrownBy(() -> provider.generate(structured()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.NOT_CONFIGURED));
            assertThat(server.requests()).isEmpty();
        }
    }
}
