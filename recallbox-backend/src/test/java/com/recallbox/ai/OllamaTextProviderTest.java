package com.recallbox.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.ai.ollama.OllamaClient;
import com.recallbox.ai.ollama.OllamaTextProvider;
import com.recallbox.config.AppProperties;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OllamaTextProviderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String OK_STRUCTURED = "{\"model\":\"qwen3.5:4b\","
            + "\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"summary\\\":[\\\"a\\\",\\\"b\\\",\\\"c\\\"],\\\"tags\\\":[\\\"x\\\"]}\"},"
            + "\"done\":true,\"done_reason\":\"stop\",\"prompt_eval_count\":110,\"eval_count\":28}";
    private static final Map<String, Object> SCHEMA = Map.of("type", "object", "properties", Map.of("summary", Map.of("type", "array")));

    private AppProperties props(String baseUrl) {
        AppProperties p = new AppProperties();
        p.getAi().getOllama().setBaseUrl(baseUrl);
        p.getAi().getOllama().setConnectTimeout(Duration.ofSeconds(1));
        p.getAi().getOllama().setReadTimeout(Duration.ofSeconds(2));
        p.getAi().getOllama().setHealthTimeout(Duration.ofMillis(500));
        p.getAi().getOllama().getSummary().setRequestsPerMinute(60_000);
        p.getAi().getOllama().getAssistant().setRequestsPerMinute(60_000);
        return p;
    }

    private OllamaTextProvider provider(AppProperties p) {
        return new OllamaTextProvider(new OllamaClient(p, MAPPER), new AiRateLimiter(), p, MAPPER);
    }

    private TextGenerationProvider.Request structured() {
        return new TextGenerationProvider.Request(
                ModelRole.SUMMARY,
                "system text",
                List.of(TextGenerationProvider.Turn.user("hello")),
                SCHEMA);
    }

    private TextGenerationProvider.Request conversation() {
        return new TextGenerationProvider.Request(
                ModelRole.ASSISTANT,
                "Answer from sources.",
                List.of(
                        TextGenerationProvider.Turn.user("first q"),
                        TextGenerationProvider.Turn.model("first a"),
                        TextGenerationProvider.Turn.user("second q")),
                null);
    }

    @Test
    void sendsChatRequestWithStructuredSchemaAndParsesTokenCounts() throws Exception {
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, OK_STRUCTURED)) {
            AppProperties p = props(server.baseUrl() + "/");   // also checks trailing slash normalization
            TextGenerationProvider.Result r = provider(p).generate(structured());

            assertThat(server.requests()).hasSize(1);
            FakeOllamaServer.Recorded req = server.requests().get(0);
            assertThat(req.method()).isEqualTo("POST");
            assertThat(req.path()).isEqualTo("/api/chat");

            JsonNode body = MAPPER.readTree(req.body());
            assertThat(body.get("model").asText()).isEqualTo("qwen3.5:4b");
            assertThat(body.get("stream").asBoolean()).isFalse();
            assertThat(body.get("think").asBoolean()).isFalse();
            assertThat(body.at("/messages/0/role").asText()).isEqualTo("system");
            assertThat(body.at("/messages/0/content").asText()).isEqualTo("system text");
            assertThat(body.at("/messages/1/role").asText()).isEqualTo("user");
            assertThat(body.at("/messages/1/content").asText()).isEqualTo("hello");
            assertThat(body.at("/format/type").asText()).isEqualTo("object");
            assertThat(body.at("/options/num_predict").asInt()).isEqualTo(2048);

            assertThat(r.modelName()).isEqualTo("qwen3.5:4b");
            assertThat(r.inputTokens()).isEqualTo(110);
            assertThat(r.outputTokens()).isEqualTo(28);
            assertThat(r.text()).contains("summary");
        }
    }

    @Test
    void mapsModelTurnRoleToAssistantAndOmitsFormatForPlainChat() throws Exception {
        String ok = "{\"model\":\"custom-local\",\"message\":{\"role\":\"assistant\",\"content\":\"Grounded answer [1].\"},\"done_reason\":\"stop\"}";
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, ok)) {
            AppProperties p = props(server.baseUrl());
            p.getAi().getOllama().getAssistant().setModel("custom-local");
            OllamaTextProvider provider = provider(p);

            assertThat(provider.modelName(ModelRole.ASSISTANT)).isEqualTo("custom-local");
            assertThat(provider.modelName(ModelRole.SUMMARY)).isEqualTo("qwen3.5:4b");

            TextGenerationProvider.Result r = provider.generate(conversation());
            JsonNode body = MAPPER.readTree(server.requests().get(0).body());
            assertThat(body.get("model").asText()).isEqualTo("custom-local");
            assertThat(body.has("format")).isFalse();
            assertThat(body.at("/messages/0/role").asText()).isEqualTo("system");
            assertThat(body.at("/messages/1/role").asText()).isEqualTo("user");
            assertThat(body.at("/messages/2/role").asText()).isEqualTo("assistant");
            assertThat(body.at("/messages/2/content").asText()).isEqualTo("first a");
            assertThat(body.at("/messages/3/role").asText()).isEqualTo("user");
            assertThat(r.text()).isEqualTo("Grounded answer [1].");
        }
    }

    @Test
    void stripsThinkBlocksFromResponseContent() throws Exception {
        String body = "{\"model\":\"qwen3.5:4b\",\"message\":{\"role\":\"assistant\",\"content\":\"<think>reasoning here</think>\\nFinal answer.\"},\"done_reason\":\"stop\"}";
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, body)) {
            assertThat(provider(props(server.baseUrl())).generate(conversation()).text()).isEqualTo("Final answer.");
        }
    }

    @Test
    void checksReachabilityAgainstApiTags() throws Exception {
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, "{\"models\":[]}")) {
            assertThat(provider(props(server.baseUrl())).isReachable()).isTrue();
            assertThat(server.requests().get(0).method()).isEqualTo("GET");
            assertThat(server.requests().get(0).path()).isEqualTo("/api/tags");
        }
        int closedPort;
        try (FakeOllamaServer server = new FakeOllamaServer()) {
            closedPort = Integer.parseInt(server.baseUrl().substring(server.baseUrl().lastIndexOf(':') + 1));
        }
        assertThat(provider(props("http://127.0.0.1:" + closedPort)).isReachable()).isFalse();
    }

    @Test
    void mapsHttpErrorsAndTruncatedStructuredOutput() throws Exception {
        try (FakeOllamaServer server = new FakeOllamaServer().reply(404, "{\"error\":\"model 'missing' not found\"}")) {
            assertThatThrownBy(() -> provider(props(server.baseUrl())).generate(conversation()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> {
                        assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.INVALID_REQUEST);
                        assertThat(e.getMessage()).contains("not found");
                    });
        }
        try (FakeOllamaServer server = new FakeOllamaServer().reply(500, "{\"error\":\"boom\"}")) {
            assertThatThrownBy(() -> provider(props(server.baseUrl())).generate(conversation()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.TRANSIENT));
        }
        try (FakeOllamaServer server = new FakeOllamaServer().reply(429, "{\"error\":\"busy\"}")) {
            assertThatThrownBy(() -> provider(props(server.baseUrl())).generate(conversation()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.RATE_LIMITED));
        }
        String truncated = "{\"model\":\"qwen3.5:4b\",\"message\":{\"content\":\"{\\\"summary\\\":[\"},\"done_reason\":\"length\"}";
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, truncated)) {
            assertThatThrownBy(() -> provider(props(server.baseUrl())).generate(structured()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BAD_RESPONSE));
        }
        String empty = "{\"model\":\"qwen3.5:4b\",\"message\":{\"content\":\"   \"},\"done_reason\":\"stop\"}";
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, empty)) {
            assertThatThrownBy(() -> provider(props(server.baseUrl())).generate(conversation()))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BAD_RESPONSE));
        }
    }

    @Test
    void failsClearlyWhenUnreachableOrUnconfigured() throws Exception {
        AppProperties unconfigured = props("");
        OllamaTextProvider p = provider(unconfigured);
        assertThat(p.isConfigured()).isFalse();
        assertThat(p.isReachable()).isFalse();
        assertThatThrownBy(() -> p.generate(conversation()))
                .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.NOT_CONFIGURED));

        int closedPort;
        try (FakeOllamaServer server = new FakeOllamaServer()) {
            closedPort = Integer.parseInt(server.baseUrl().substring(server.baseUrl().lastIndexOf(':') + 1));
        }
        assertThatThrownBy(() -> provider(props("http://127.0.0.1:" + closedPort)).generate(conversation()))
                .isInstanceOfSatisfying(AiProviderException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.TRANSIENT);
                    assertThat(e.getMessage()).contains("not reachable");
                });
    }
}
