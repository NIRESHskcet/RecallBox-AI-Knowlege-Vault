package com.recallbox.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recallbox.ai.EmbeddingMath;
import com.recallbox.ai.EmbeddingProvider;
import com.recallbox.ai.ModelRole;
import com.recallbox.ai.TextGenerationProvider;
import com.recallbox.entity.User;
import com.recallbox.processing.JobWorker;
import com.recallbox.repository.ChunkEmbeddingRepository;
import com.recallbox.repository.UserRepository;
import com.recallbox.security.JwtService;
import com.recallbox.service.UserService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Full-stack tests against a real PostgreSQL + pgvector (Testcontainers; skipped automatically when Docker is unavailable).
 * Runs the Flyway migration, Hibernate schema validation, the security chain, the REST API and the background pipeline.
 * Gemini is replaced by deterministic fakes; page extraction talks to a local HTTP server.
 *
 * Image: pgvector/pgvector:pg17 by default; override with env TEST_PGVECTOR_IMAGE (e.g. a PostgreSQL 19 + pgvector 0.8.7 image).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ApiIntegrationTest {

    private static final DockerImageName IMAGE = DockerImageName
            .parse(System.getenv().getOrDefault("TEST_PGVECTOR_IMAGE", "pgvector/pgvector:pg17"))
            .asCompatibleSubstituteFor("postgres");

    @Container
    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>(IMAGE);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", PG::getJdbcUrl);
        r.add("spring.datasource.username", PG::getUsername);
        r.add("spring.datasource.password", PG::getPassword);
        r.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        r.add("spring.security.oauth2.client.registration.google.client-id", () -> "test-client-id");
        r.add("spring.security.oauth2.client.registration.google.client-secret", () -> "test-client-secret");
        r.add("recallbox.security.jwt-secret", () -> "integration-test-secret-integration-test-secret-1234");
        r.add("recallbox.processing.poll-interval", () -> "PT1H");
        r.add("recallbox.rate-limit.enabled", () -> "false");
        r.add("recallbox.extraction.allow-private-addresses", () -> "true");
        r.add("recallbox.search.semantic-min-score", () -> "0.05");
        r.add("recallbox.assistant.min-score", () -> "0.05");
        r.add("recallbox.account.purge-delay", () -> "PT0S");
        r.add("recallbox.account.purge-interval", () -> "PT1H");
        r.add("recallbox.ai.gemini.api-key", () -> "test-key");
    }

    /** Deterministic stand-ins for Gemini: hashed bag-of-words vectors and canned summary / answer text. */
    @TestConfiguration
    static class FakeAi {
        @Bean
        @Primary
        TextGenerationProvider fakeText() {
            return new TextGenerationProvider() {
                @Override public Result generate(Request r) {
                    if (r.responseSchema() != null) {
                        return new Result("{\"summary\":[\"First point.\",\"Second point.\",\"Third point.\"],\"tags\":[\"Testing\",\"Spring Boot\"]}", "fake-summary-model", 11, 7);
                    }
                    return new Result("Your saved resources describe this topic [1].", "fake-assistant-model", 21, 9);
                }
                @Override public String modelName(ModelRole role) { return "fake-" + role; }
                @Override public boolean isConfigured() { return true; }
            };
        }

        @Bean
        @Primary
        EmbeddingProvider fakeEmbeddings() {
            return new EmbeddingProvider() {
                @Override public String modelName() { return "fake-embedding"; }
                @Override public int dimensions() { return 1536; }
                @Override public boolean isConfigured() { return true; }
                @Override public float[] embedQuery(String text) { return embed(text); }
                @Override public List<float[]> embedDocuments(List<String> texts) { return texts.stream().map(FakeAi::embed).toList(); }
            };
        }

        static float[] embed(String text) {
            float[] v = new float[1536];
            for (String w : text.toLowerCase().split("\\W+")) {
                if (w.length() < 3) continue;
                v[Math.floorMod(w.hashCode(), 1536)] += 1f;
            }
            boolean any = false;
            for (float f : v) if (f != 0f) { any = true; break; }
            if (!any) v[0] = 1f;
            return EmbeddingMath.l2Normalize(v);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;
    @Autowired JobWorker worker;
    @Autowired ChunkEmbeddingRepository chunks;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserService userService;

    // ------------------------------------------------------------------ helpers

    private User newUser() {
        User u = new User();
        u.setGoogleSubject("sub-" + UUID.randomUUID());
        u.setEmail("user-" + UUID.randomUUID() + "@example.com");
        u.setDisplayName("Test User");
        return users.save(u);
    }

    private String bearer(User u) { return "Bearer " + jwt.createAccessToken(u.getId(), u.getEmail()); }

    private ResultActions postJson(String path, String token, String body) throws Exception {
        return mvc.perform(post(path).header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String idOf(MvcResult r) throws Exception { return JsonPath.read(r.getResponse().getContentAsString(), "$.id"); }

    private String createNote(String token, String title, String content) throws Exception {
        MvcResult r = postJson("/api/v1/resources", token, "{\"resourceType\":\"NOTE\",\"title\":\"" + title + "\",\"content\":\"" + content + "\"}")
                .andExpect(status().isCreated()).andReturn();
        return idOf(r);
    }

    /** Runs the worker until the resource reaches the expected processing status. */
    private void awaitStatus(String token, String id, String expected) {
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(250)).untilAsserted(() -> {
            worker.poll();
            mvc.perform(get("/api/v1/resources/" + id).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.processingStatus").value(expected));
        });
    }

    /** Waits until no QUEUED/PROCESSING job remains for the resource (the status flips to READY slightly before the last job row is closed). */
    private void awaitNoActiveJobs(String id) {
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(200)).untilAsserted(() ->
                assertThat(jdbc.queryForObject("select count(*) from processing_jobs where resource_id = ? and status in ('QUEUED','PROCESSING')",
                        Integer.class, UUID.fromString(id))).isZero());
    }

    /** Tests that save real-looking URLs must not leave runnable jobs behind (a later worker poll would try to fetch them over the network). */
    private void cancelPendingJobs(User... owners) {
        for (User u : owners) {
            jdbc.update("update processing_jobs set status = 'CANCELLED' where user_id = ? and status in ('QUEUED','PROCESSING')", u.getId());
        }
    }

    private static HttpServer pageServer() throws IOException {
        String page = "<html lang=\"en\"><head><title>Local Test Page</title><meta name=\"description\" content=\"A page served locally for tests.\"></head>"
                + "<body><nav>menu links</nav><article><h1>Local Test Page</h1><p>" + "Kubernetes deployments roll out new versions gradually and safely. ".repeat(6)
                + "</p></article><footer>footer</footer></body></html>";
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/page", ex -> {
            byte[] b = page.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        s.createContext("/missing", ex -> { ex.sendResponseHeaders(404, -1); ex.close(); });
        s.start();
        return s;
    }

    // ------------------------------------------------------------------ database

    @Test
    void migrationAppliedAndPgvectorIsAvailable() {
        String ext = jdbc.queryForObject("select extversion from pg_extension where extname = 'vector'", String.class);
        assertThat(ext).isNotBlank();
        Integer typmod = jdbc.queryForObject("select a.atttypmod from pg_attribute a join pg_class c on c.oid = a.attrelid "
                + "where c.relname = 'embeddings' and a.attname = 'embedding'", Integer.class);
        assertThat(typmod).isEqualTo(1536);
    }

    // ------------------------------------------------------------------ security

    @Test
    void unauthenticatedRequestsGetTheDocumentedJson401() throws Exception {
        mvc.perform(get("/api/v1/resources")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED")).andExpect(jsonPath("$.status").value(401));
        mvc.perform(get("/api/v1/resources").header("Authorization", "Bearer not-a-token")).andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsTheProfileOfTheTokenOwner() throws Exception {
        User u = newUser();
        mvc.perform(get("/api/v1/users/me").header("Authorization", bearer(u)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(u.getId().toString()))
                .andExpect(jsonPath("$.email").value(u.getEmail())).andExpect(jsonPath("$.displayName").value("Test User"));
    }

    @Test
    void refreshWithoutCookieIsRejectedAndUntrustedOriginIsForbidden() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(post("/api/v1/auth/refresh").header("Origin", "https://evil.example")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout").header("Origin", "http://localhost:5173")).andExpect(status().isNoContent());
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ resources

    @Test
    void noteLifecycleCreateListPatchFavoriteCollectionDelete() throws Exception {
        User u = newUser();
        String t = bearer(u);
        MvcResult created = postJson("/api/v1/resources", t, "{\"resourceType\":\"NOTE\",\"title\":\"Spring notes\",\"content\":\"Auth and authorization notes.\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Spring notes"))
                .andExpect(jsonPath("$.resourceType").value("NOTE"))
                .andExpect(jsonPath("$.processingStatus").value("QUEUED"))
                .andExpect(jsonPath("$.extractionStatus").value("SKIPPED"))
                .andExpect(jsonPath("$.aiStatus").value("QUEUED"))
                .andExpect(jsonPath("$.url").doesNotExist()).andReturn();
        String id = idOf(created);

        mvc.perform(get("/api/v1/resources").header("Authorization", t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.items[0].id").value(id));

        mvc.perform(patch("/api/v1/resources/" + id).header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Renamed\",\"description\":\"My description\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Renamed")).andExpect(jsonPath("$.description").value("My description"));

        mvc.perform(put("/api/v1/resources/" + id + "/favorite").header("Authorization", t)).andExpect(status().isNoContent());
        mvc.perform(put("/api/v1/resources/" + id + "/favorite").header("Authorization", t)).andExpect(status().isNoContent());   // idempotent
        mvc.perform(get("/api/v1/favorites").header("Authorization", t)).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(id));
        mvc.perform(get("/api/v1/resources").param("favorite", "true").header("Authorization", t)).andExpect(jsonPath("$.totalItems").value(1));

        MvcResult col = postJson("/api/v1/collections", t, "{\"name\":\"Backend\",\"description\":\"Java things\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.resourceCount").value(0)).andReturn();
        String cid = idOf(col);
        postJson("/api/v1/collections", t, "{\"name\":\"backend\"}").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
        mvc.perform(post("/api/v1/collections/" + cid + "/resources/" + id).header("Authorization", t)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/collections").header("Authorization", t)).andExpect(jsonPath("$[0].resourceCount").value(1));
        mvc.perform(get("/api/v1/resources").param("collectionId", cid).header("Authorization", t)).andExpect(jsonPath("$.items[0].collections[0].name").value("Backend"));
        mvc.perform(delete("/api/v1/collections/" + cid + "/resources/" + id).header("Authorization", t)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/collections/" + cid).header("Authorization", t)).andExpect(jsonPath("$.resourceCount").value(0));

        mvc.perform(delete("/api/v1/resources/" + id + "/favorite").header("Authorization", t)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/favorites").header("Authorization", t)).andExpect(jsonPath("$.totalItems").value(0));

        mvc.perform(delete("/api/v1/resources/" + id).header("Authorization", t)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/resources/" + id).header("Authorization", t)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void duplicateUrlsAreDetectedAfterCanonicalizationWith409AndTheExistingId() throws Exception {
        User u = newUser();
        User other = newUser();
        String t = bearer(u);
        String path = "dup-" + UUID.randomUUID();
        MvcResult first = postJson("/api/v1/resources", t, "{\"url\":\"https://example.com/" + path + "\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.resourceType").value("WEBSITE"))
                .andExpect(jsonPath("$.processingStatus").value("QUEUED")).andExpect(jsonPath("$.extractionStatus").value("QUEUED")).andReturn();
        String id = idOf(first);
        postJson("/api/v1/resources", t, "{\"url\":\"HTTPS://EXAMPLE.com:443/" + path + "?utm_source=newsletter#top\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RESOURCE_ALREADY_EXISTS")).andExpect(jsonPath("$.existingResourceId").value(id));
        // another user may save the same URL
        postJson("/api/v1/resources", bearer(other), "{\"url\":\"https://example.com/" + path + "\"}").andExpect(status().isCreated());
        cancelPendingJobs(u, other);
    }

    @Test
    void typeIsDetectedFromTheUrl() throws Exception {
        User u = newUser();
        String t = bearer(u);
        postJson("/api/v1/resources", t, "{\"url\":\"https://github.com/spring-projects/spring-boot\"}").andExpect(jsonPath("$.resourceType").value("GITHUB"));
        postJson("/api/v1/resources", t, "{\"url\":\"https://www.youtube.com/watch?v=dQw4w9WgXcQ\"}").andExpect(jsonPath("$.resourceType").value("YOUTUBE"));
        cancelPendingJobs(u);
    }

    @Test
    void validationErrorsUseTheDocumentedErrorBody() throws Exception {
        String t = bearer(newUser());
        postJson("/api/v1/resources", t, "{\"url\":\"ftp://example.com/x\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR")).andExpect(jsonPath("$.fieldErrors[0].field").value("url"))
                .andExpect(jsonPath("$.path").value("/api/v1/resources")).andExpect(jsonPath("$.timestamp").exists()).andExpect(jsonPath("$.traceId").exists());
        postJson("/api/v1/resources", t, "{\"resourceType\":\"NOTE\",\"title\":\"No content\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("content"));
        postJson("/api/v1/resources", t, "{not json").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        postJson("/api/v1/resources", t, "{\"url\":\"https://example.com/x\",\"collectionIds\":[\"" + UUID.randomUUID() + "\"]}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("collectionIds"));
        mvc.perform(get("/api/v1/resources").param("size", "101").header("Authorization", t)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/resources").param("sort", "password,asc").header("Authorization", t)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/resources").param("type", "NOPE").header("Authorization", t)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/resources/not-a-uuid").header("Authorization", t)).andExpect(status().isBadRequest());
    }

    @Test
    void usersCanNeverSeeOrModifyEachOthersData() throws Exception {
        String a = bearer(newUser());
        String b = bearer(newUser());
        String id = createNote(a, "Private", "Secret content");
        String cid = idOf(postJson("/api/v1/collections", a, "{\"name\":\"Mine\"}").andReturn());

        mvc.perform(get("/api/v1/resources/" + id).header("Authorization", b)).andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/resources/" + id).header("Authorization", b).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\"}")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/resources/" + id).header("Authorization", b)).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/resources/" + id + "/favorite").header("Authorization", b)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/resources/" + id + "/process").header("Authorization", b)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/collections/" + cid).header("Authorization", b)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/collections/" + cid + "/resources/" + id).header("Authorization", b)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/resources").header("Authorization", b)).andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get("/api/v1/resources/" + id).header("Authorization", a)).andExpect(status().isOk());
    }

    @Test
    void keywordSearchMatchesTitleDescriptionAndReportsMatchType() throws Exception {
        String t = bearer(newUser());
        createNote(t, "Kubernetes basics", "pods and services");
        createNote(t, "Cooking", "pasta recipes");
        mvc.perform(get("/api/v1/search").param("q", "kubern").header("Authorization", t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].title").value("Kubernetes basics"))
                .andExpect(jsonPath("$.items[0].matchType").value("TITLE"));
        mvc.perform(get("/api/v1/search").param("q", "%").header("Authorization", t)).andExpect(jsonPath("$.totalItems").value(0));   // LIKE wildcards are escaped
        mvc.perform(get("/api/v1/search").param("q", " ").header("Authorization", t)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/resources").param("q", "cooking").param("type", "NOTE").header("Authorization", t)).andExpect(jsonPath("$.totalItems").value(1));
    }

    // ------------------------------------------------------------------ pipeline

    @Test
    void noteIsSummarizedTaggedEmbeddedAndFindableSemantically() throws Exception {
        User owner = newUser();
        String t = bearer(owner);
        String id = createNote(t, "Kubernetes rollout strategy", "Kubernetes deployments roll out new container versions gradually using rolling updates and readiness probes.");

        awaitStatus(t, id, "READY");

        mvc.perform(get("/api/v1/resources/" + id).header("Authorization", t)).andExpect(jsonPath("$.aiStatus").value("READY"))
                .andExpect(jsonPath("$.summary.text").value("- First point.\n- Second point.\n- Third point."))
                .andExpect(jsonPath("$.tags[?(@.name=='Testing')].origin").value("AI"));
        mvc.perform(get("/api/v1/resources/" + id + "/summary").header("Authorization", t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("- First point.\n- Second point.\n- Third point."));
        mvc.perform(get("/api/v1/resources").param("tag", "spring boot").header("Authorization", t)).andExpect(jsonPath("$.totalItems").value(1));
        assertThat(chunks.countChunks(UUID.fromString(id))).isPositive();

        // semantic search finds it for the owner...
        postJson("/api/v1/search/semantic", t, "{\"query\":\"kubernetes rolling updates\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].resourceId").value(id)).andExpect(jsonPath("$.items[0].score").isNumber());
        // ...and never for another user (isolation is enforced inside the SQL statement)
        postJson("/api/v1/search/semantic", bearer(newUser()), "{\"query\":\"kubernetes rolling updates\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
        postJson("/api/v1/search/semantic", t, "{\"query\":\"\"}").andExpect(status().isBadRequest());

        // assistant: grounded answer with a citation that resolves to the saved resource
        String cid = idOf(postJson("/api/v1/assistant/conversations", t, "{\"title\":\"Kube\"}").andExpect(status().isCreated()).andReturn());
        postJson("/api/v1/assistant/conversations/" + cid + "/messages", t, "{\"content\":\"How do kubernetes rolling updates work?\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userMessage.role").value("USER"))
                .andExpect(jsonPath("$.assistantMessage.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.assistantMessage.content").value("Your saved resources describe this topic [1]."))
                .andExpect(jsonPath("$.sources[0].resourceId").value(id))
                .andExpect(jsonPath("$.sources[0].citationLabel").value("[1]"))
                .andExpect(jsonPath("$.sources[0].title").value("Kubernetes rollout strategy"));
        mvc.perform(get("/api/v1/assistant/conversations/" + cid).header("Authorization", t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2)).andExpect(jsonPath("$.messages[1].sources[0].resourceId").value(id));
        mvc.perform(get("/api/v1/assistant/conversations").header("Authorization", t)).andExpect(jsonPath("$[0].id").value(cid));
        mvc.perform(get("/api/v1/assistant/conversations/" + cid).header("Authorization", bearer(newUser()))).andExpect(status().isNotFound());

        // deleting the resource removes chunks/embeddings (database cascade)
        mvc.perform(delete("/api/v1/resources/" + id).header("Authorization", t)).andExpect(status().isNoContent());
        assertThat(chunks.countChunks(UUID.fromString(id))).isZero();
    }

    @Test
    void assistantAdmitsWhenSavedResourcesDoNotCoverTheQuestionWithoutCallingTheModel() throws Exception {
        String t = bearer(newUser());
        String cid = idOf(postJson("/api/v1/assistant/conversations", t, "{}").andExpect(status().isCreated()).andReturn());
        postJson("/api/v1/assistant/conversations/" + cid + "/messages", t, "{\"content\":\"What is the capital of France?\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.assistantMessage.content").value(org.hamcrest.Matchers.containsString("couldn't find anything")))
                .andExpect(jsonPath("$.sources.length()").value(0));
    }

    @Test
    void webPageIsFetchedCleanedAndProcessed() throws Exception {
        HttpServer server = pageServer();
        try {
            String t = bearer(newUser());
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/page";
            String id = idOf(postJson("/api/v1/resources", t, "{\"url\":\"" + url + "\"}").andExpect(status().isCreated()).andReturn());

            awaitStatus(t, id, "READY");

            mvc.perform(get("/api/v1/resources/" + id).header("Authorization", t))
                    .andExpect(jsonPath("$.title").value("Local Test Page"))
                    .andExpect(jsonPath("$.description").value("A page served locally for tests."))
                    .andExpect(jsonPath("$.sourceDomain").value("127.0.0.1"))
                    .andExpect(jsonPath("$.extractionStatus").value("READY"))
                    .andExpect(jsonPath("$.summary.text").exists());
            assertThat(chunks.countChunks(UUID.fromString(id))).isPositive();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void unreachablePageEndsInFailedWithoutRetryingForever() throws Exception {
        HttpServer server = pageServer();
        try {
            String t = bearer(newUser());
            String id = idOf(postJson("/api/v1/resources", t, "{\"url\":\"http://127.0.0.1:" + server.getAddress().getPort() + "/missing\"}").andReturn());

            awaitStatus(t, id, "FAILED");

            mvc.perform(get("/api/v1/resources/" + id).header("Authorization", t)).andExpect(jsonPath("$.extractionStatus").value("FAILED"))
                    .andExpect(jsonPath("$.aiStatus").value("SKIPPED"));
            mvc.perform(get("/api/v1/resources/" + id + "/summary").header("Authorization", t)).andExpect(status().isNotFound());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reprocessQueuesAJobAndIsIdempotentWhileWorkIsPending() throws Exception {
        String t = bearer(newUser());
        String id = createNote(t, "Reprocess me", "Some content to process again and again for testing purposes.");
        awaitStatus(t, id, "READY");
        awaitNoActiveJobs(id);

        MvcResult first = mvc.perform(post("/api/v1/resources/" + id + "/process").header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mode\":\"REPROCESS\"}")).andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.resourceId").value(id)).andReturn();
        String jobId = JsonPath.read(first.getResponse().getContentAsString(), "$.jobId");
        mvc.perform(post("/api/v1/resources/" + id + "/process").header("Authorization", t)).andExpect(status().isAccepted()).andExpect(jsonPath("$.jobId").value(jobId));
        mvc.perform(get("/api/v1/resources/" + id + "/status").header("Authorization", t)).andExpect(jsonPath("$.processingStatus").value("QUEUED"))
                .andExpect(jsonPath("$.activeJob.id").value(jobId));
        mvc.perform(post("/api/v1/resources/" + id + "/process").header("Authorization", t).contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"OTHER\"}"))
                .andExpect(status().isBadRequest());

        awaitStatus(t, id, "READY");
    }

    @Test
    void vectorSearchSqlIsScopedToTheUserAndRanksBySimilarity() throws Exception {
        User a = newUser();
        User b = newUser();
        String ta = bearer(a);
        String ra = createNote(ta, "Alpha", "alpha content");
        String rb = createNote(bearer(b), "Beta", "beta content");
        float[] vecA = FakeAi.embed("alpha vector words here");
        float[] vecB = FakeAi.embed("alpha vector words here");   // identical on purpose: B must still never be returned to A
        chunks.replaceChunks(UUID.fromString(ra), List.of(new ChunkEmbeddingRepository.NewChunk(0, "alpha vector words here", 5, 0, 23)), List.of(vecA), "fake-embedding", 1536);
        chunks.replaceChunks(UUID.fromString(rb), List.of(new ChunkEmbeddingRepository.NewChunk(0, "alpha vector words here", 5, 0, 23)), List.of(vecB), "fake-embedding", 1536);

        List<ChunkEmbeddingRepository.SearchHit> hits = chunks.searchResources(a.getId(), vecA, "fake-embedding", 0.0, 10);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).resourceId()).isEqualTo(UUID.fromString(ra));
        assertThat(hits.get(0).score()).isGreaterThan(0.99);
        assertThat(chunks.searchResources(a.getId(), vecA, "some-other-model", 0.0, 10)).isEmpty();   // embeddings of different models are never mixed
    }

    // ------------------------------------------------------------------ account

    @Test
    void accountDeletionRevokesAndPurgesEverything() throws Exception {
        User u = newUser();
        String t = bearer(u);
        String id = createNote(t, "To be purged", "Soon gone content for the purge test.");
        awaitStatus(t, id, "READY");

        mvc.perform(delete("/api/v1/users/me").header("Authorization", t)).andExpect(status().isAccepted());
        userService.purgeDeletedAccounts();

        assertThat(users.findById(u.getId())).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from resources where user_id = ?", Integer.class, u.getId())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from resource_chunks where resource_id = ?", Integer.class, UUID.fromString(id))).isZero();
        assertThat(jdbc.queryForObject("select count(*) from processing_jobs where user_id = ?", Integer.class, u.getId())).isZero();
    }
}
