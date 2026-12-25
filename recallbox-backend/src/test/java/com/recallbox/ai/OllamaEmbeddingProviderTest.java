package com.recallbox.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.ai.ollama.OllamaClient;
import com.recallbox.ai.ollama.OllamaEmbeddingProvider;
import com.recallbox.config.AppProperties;
import java.time.Duration;
import java.util.List;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

class OllamaEmbeddingProviderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AppProperties props(String baseUrl, int dims) {
        AppProperties p = new AppProperties();
        p.getAi().getOllama().setBaseUrl(baseUrl);
        p.getAi().getOllama().setConnectTimeout(Duration.ofSeconds(1));
        p.getAi().getOllama().setReadTimeout(Duration.ofSeconds(2));
        p.getAi().getOllama().getEmbedding().setDimensions(dims);
        p.getAi().getOllama().getEmbedding().setRequestsPerMinute(60_000);
        return p;
    }

    private OllamaEmbeddingProvider provider(AppProperties p) {
        return new OllamaEmbeddingProvider(new OllamaClient(p, MAPPER), new AiRateLimiter(), p, MAPPER);
    }

    private static String embedding(double... v) {
        StringBuilder sb = new StringBuilder("{\"embedding\":[");
        for (int i = 0; i < v.length; i++) sb.append(i > 0 ? "," : "").append(v[i]);
        return sb.append("]}").toString();
    }

    @Test
    void embedQueryCallsOllamaEmbeddingsEndpointAndNormalizes() throws Exception {
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, embedding(3, 4, 0))) {
            float[] v = provider(props(server.baseUrl(), 3)).embedQuery("hello world");

            FakeOllamaServer.Recorded req = server.requests().get(0);
            assertThat(req.method()).isEqualTo("POST");
            assertThat(req.path()).isEqualTo("/api/embeddings");
            JsonNode body = MAPPER.readTree(req.body());
            assertThat(body.get("model").asText()).isEqualTo("nomic-embed-text");
            assertThat(body.get("prompt").asText()).isEqualTo("hello world");
            assertThat(v).hasSize(3);
            assertThat(v[0]).isCloseTo(0.6f, Offset.offset(1e-6f));
            assertThat(v[1]).isCloseTo(0.8f, Offset.offset(1e-6f));
            assertThat(EmbeddingMath.norm(v)).isCloseTo(1.0, Offset.offset(1e-6));
        }
    }

    @Test
    void embedDocumentsPreservesOrderAndNormalizesEachVector() throws Exception {
        try (FakeOllamaServer server = new FakeOllamaServer()
                .reply(200, embedding(1, 0, 0))
                .reply(200, embedding(0, 2, 0))
                .reply(200, embedding(0, 0, 5))) {
            List<float[]> out = provider(props(server.baseUrl(), 3)).embedDocuments(List.of("a", "b", "c"));

            assertThat(out).hasSize(3);
            assertThat(out.get(0)[0]).isEqualTo(1f);
            assertThat(out.get(1)[1]).isEqualTo(1f);
            assertThat(out.get(2)[2]).isEqualTo(1f);
            assertThat(server.requests()).hasSize(3);
            assertThat(MAPPER.readTree(server.requests().get(1).body()).get("prompt").asText()).isEqualTo("b");
        }
    }

    @Test
    void rejectsWrongDimensionsAndMissingValues() throws Exception {
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, embedding(1, 2, 3, 4))) {
            assertThatThrownBy(() -> provider(props(server.baseUrl(), 3)).embedQuery("x"))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> {
                        assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BAD_RESPONSE);
                        assertThat(e.getMessage()).contains("4-dimensional").contains("3 dimensions");
                    });
        }
        try (FakeOllamaServer server = new FakeOllamaServer().reply(200, "{}")) {
            assertThatThrownBy(() -> provider(props(server.baseUrl(), 3)).embedQuery("x"))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BAD_RESPONSE));
        }
    }

    @Test
    void defaultsToNomicEmbedTextAnd768Dimensions() {
        AppProperties p = new AppProperties();
        OllamaEmbeddingProvider provider = provider(p);
        assertThat(provider.modelName()).isEqualTo("nomic-embed-text");
        assertThat(provider.dimensions()).isEqualTo(768);
    }

    @Test
    void rejectsBlankTextAndReportsUnconfiguredOrUnreachable() throws Exception {
        try (FakeOllamaServer server = new FakeOllamaServer()) {
            OllamaEmbeddingProvider p = provider(props(server.baseUrl(), 3));
            assertThatThrownBy(() -> p.embedQuery("   ")).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> p.embedDocuments(List.of("ok", " "))).isInstanceOf(IllegalArgumentException.class);
        }

        OllamaEmbeddingProvider unconfigured = provider(props("", 3));
        assertThat(unconfigured.isConfigured()).isFalse();
        assertThatThrownBy(() -> unconfigured.embedQuery("hi"))
                .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.NOT_CONFIGURED));

        int closedPort;
        try (FakeOllamaServer server = new FakeOllamaServer()) {
            closedPort = Integer.parseInt(server.baseUrl().substring(server.baseUrl().lastIndexOf(':') + 1));
        }
        assertThatThrownBy(() -> provider(props("http://127.0.0.1:" + closedPort, 3)).embedQuery("hi"))
                .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.TRANSIENT));
    }
}
