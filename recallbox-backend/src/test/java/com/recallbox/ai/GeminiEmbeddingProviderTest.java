package com.recallbox.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.ai.gemini.GeminiClient;
import com.recallbox.ai.gemini.GeminiEmbeddingProvider;
import com.recallbox.config.AppProperties;
import java.util.List;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

class GeminiEmbeddingProviderTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AppProperties props(FakeGeminiServer server, int dims) {
        AppProperties p = new AppProperties();
        p.getAi().getGemini().setBaseUrl(server.baseUrl());
        p.getAi().getGemini().setApiKey("test-key");
        p.getAi().getGemini().getEmbedding().setDimensions(dims);
        p.getAi().getGemini().getEmbedding().setRequestsPerMinute(60_000);
        p.getAi().getGemini().getEmbedding().setBatchSize(2);
        return p;
    }

    private GeminiEmbeddingProvider provider(AppProperties p) {
        return new GeminiEmbeddingProvider(new GeminiClient(p, MAPPER), new AiRateLimiter(), p, MAPPER);
    }

    private static String values(double... v) {
        StringBuilder sb = new StringBuilder("{\"values\":[");
        for (int i = 0; i < v.length; i++) sb.append(i > 0 ? "," : "").append(v[i]);
        return sb.append("]}").toString();
    }

    @Test
    void embedQueryUsesRetrievalQueryTaskDimensionsModelAndNormalizes() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, "{\"embedding\":" + values(3, 4, 0) + "}")) {
            AppProperties p = props(server, 3);
            float[] v = provider(p).embedQuery("hello world");

            FakeGeminiServer.Recorded req = server.requests().get(0);
            assertThat(req.path()).isEqualTo("/v1beta/models/gemini-embedding-001:embedContent");
            assertThat(req.apiKey()).isEqualTo("test-key");
            JsonNode body = MAPPER.readTree(req.body());
            assertThat(body.get("model").asText()).isEqualTo("models/gemini-embedding-001");
            assertThat(body.at("/content/parts/0/text").asText()).isEqualTo("hello world");
            assertThat(body.at("/embedContentConfig/taskType").asText()).isEqualTo("RETRIEVAL_QUERY");
            assertThat(body.at("/embedContentConfig/outputDimensionality").asInt()).isEqualTo(3);
            assertThat(EmbeddingMath.norm(v)).isCloseTo(1.0, Offset.offset(1e-6));
        }
    }

    @Test
    void embedDocumentsBatchesRequestsAndPreservesOrder() throws Exception {
        String first = "{\"embeddings\":[" + values(1, 0, 0) + "," + values(0, 2, 0) + "]}";
        String second = "{\"embeddings\":[" + values(0, 0, 5) + "]}";
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, first).reply(200, second)) {
            List<float[]> out = provider(props(server, 3)).embedDocuments(List.of("a", "b", "c"));

            assertThat(out).hasSize(3);
            assertThat(out.get(0)[0]).isEqualTo(1f);
            assertThat(out.get(1)[1]).isEqualTo(1f);   // normalized from 2
            assertThat(out.get(2)[2]).isEqualTo(1f);   // normalized from 5
            assertThat(server.requests()).hasSize(2);   // batch size 2 -> two API calls
            FakeGeminiServer.Recorded req = server.requests().get(0);
            assertThat(req.path()).isEqualTo("/v1beta/models/gemini-embedding-001:batchEmbedContents");
            JsonNode body = MAPPER.readTree(req.body());
            assertThat(body.get("requests")).hasSize(2);
            assertThat(body.at("/requests/0/embedContentConfig/taskType").asText()).isEqualTo("RETRIEVAL_DOCUMENT");
            assertThat(body.at("/requests/1/model").asText()).isEqualTo("models/gemini-embedding-001");
        }
    }

    @Test
    void rejectsWrongDimensionsInsteadOfStoringThem() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, "{\"embedding\":" + values(1, 2, 3, 4) + "}")) {
            assertThatThrownBy(() -> provider(props(server, 3)).embedQuery("x"))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> {
                        assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BAD_RESPONSE);
                        assertThat(e.getMessage()).contains("4-dimensional").contains("3 dimensions");
                    });
        }
    }

    @Test
    void rejectsCountMismatchInBatchResponses() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer().reply(200, "{\"embeddings\":[" + values(1, 0, 0) + "]}")) {
            assertThatThrownBy(() -> provider(props(server, 3)).embedDocuments(List.of("a", "b")))
                    .isInstanceOfSatisfying(AiProviderException.class, e -> assertThat(e.getKind()).isEqualTo(AiProviderException.Kind.BAD_RESPONSE));
        }
    }

    @Test
    void fallsBackToDeprecatedTopLevelFieldsWhenConfigObjectIsRejected() throws Exception {
        String reject = "{\"error\":{\"code\":400,\"message\":\"Unknown name embedContentConfig\",\"status\":\"INVALID_ARGUMENT\"}}";
        try (FakeGeminiServer server = new FakeGeminiServer().reply(400, reject).reply(200, "{\"embedding\":" + values(1, 1, 1) + "}")) {
            provider(props(server, 3)).embedQuery("x");
            assertThat(server.requests()).hasSize(2);
            JsonNode second = MAPPER.readTree(server.requests().get(1).body());
            assertThat(second.get("taskType").asText()).isEqualTo("RETRIEVAL_QUERY");
            assertThat(second.get("outputDimensionality").asInt()).isEqualTo(3);
            assertThat(second.has("embedContentConfig")).isFalse();
        }
    }

    @Test
    void embeddingModelAndDimensionsAreConfigurable() throws Exception {
        try (FakeGeminiServer server = new FakeGeminiServer()) {
            AppProperties p = props(server, 768);
            p.getAi().getGemini().getEmbedding().setModel("some-other-embedding-model");
            GeminiEmbeddingProvider provider = provider(p);
            assertThat(provider.modelName()).isEqualTo("some-other-embedding-model");
            assertThat(provider.dimensions()).isEqualTo(768);
        }
    }
}
