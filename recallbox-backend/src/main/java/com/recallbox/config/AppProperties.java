package com.recallbox.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed binding for every {@code recallbox.*} property (see application.yml).
 * Plain getters/setters are used on purpose: JavaBean binding is the most predictable across Boot versions.
 */
@ConfigurationProperties(prefix = "recallbox")
public class AppProperties {

    private final Database database = new Database();
    private final Frontend frontend = new Frontend();
    private final Cors cors = new Cors();
    private final Security security = new Security();
    private final Account account = new Account();
    private final RateLimit rateLimit = new RateLimit();
    private final Extraction extraction = new Extraction();
    private final Processing processing = new Processing();
    private final Chunking chunking = new Chunking();
    private final Search search = new Search();
    private final Assistant assistant = new Assistant();
    private final Ai ai = new Ai();

    public Database getDatabase() { return database; }
    public Frontend getFrontend() { return frontend; }
    public Cors getCors() { return cors; }
    public Security getSecurity() { return security; }
    public Account getAccount() { return account; }
    public RateLimit getRateLimit() { return rateLimit; }
    public Extraction getExtraction() { return extraction; }
    public Processing getProcessing() { return processing; }
    public Chunking getChunking() { return chunking; }
    public Search getSearch() { return search; }
    public Assistant getAssistant() { return assistant; }
    public Ai getAi() { return ai; }

    public static class Database {
        private boolean verifyOnStartup = true;
        private int expectedMinServerVersionNum = 150000;
        public boolean isVerifyOnStartup() { return verifyOnStartup; }
        public void setVerifyOnStartup(boolean v) { this.verifyOnStartup = v; }
        public int getExpectedMinServerVersionNum() { return expectedMinServerVersionNum; }
        public void setExpectedMinServerVersionNum(int v) { this.expectedMinServerVersionNum = v; }
    }

    public static class Frontend {
        private String baseUrl = "http://localhost:5173";
        private String callbackPath = "/auth/callback";
        private String loginPath = "/login";
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String v) { this.baseUrl = v; }
        public String normalizedBaseUrl() {
            if (baseUrl == null) return "";
            String trimmed = baseUrl.trim();
            while (trimmed.endsWith("/")) {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            return trimmed;
        }
        public String getCallbackPath() { return callbackPath; }
        public void setCallbackPath(String v) { this.callbackPath = v; }
        public String getLoginPath() { return loginPath; }
        public void setLoginPath(String v) { this.loginPath = v; }
    }

    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:5173"));
        public List<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(List<String> v) { this.allowedOrigins = v; }
    }

    public static class Security {
        private String jwtSecret;
        private String jwtIssuer = "recallbox";
        private Duration accessTokenTtl = Duration.ofMinutes(15);
        private Duration refreshTokenTtl = Duration.ofDays(30);
        private String refreshCookieName = "recallbox_refresh";
        private boolean cookieSecure = false;
        private String cookieSameSite = "Lax";
        private String cookieDomain = "";
        public String getJwtSecret() { return jwtSecret; }
        public void setJwtSecret(String v) { this.jwtSecret = v; }
        public String getJwtIssuer() { return jwtIssuer; }
        public void setJwtIssuer(String v) { this.jwtIssuer = v; }
        public Duration getAccessTokenTtl() { return accessTokenTtl; }
        public void setAccessTokenTtl(Duration v) { this.accessTokenTtl = v; }
        public Duration getRefreshTokenTtl() { return refreshTokenTtl; }
        public void setRefreshTokenTtl(Duration v) { this.refreshTokenTtl = v; }
        public String getRefreshCookieName() { return refreshCookieName; }
        public void setRefreshCookieName(String v) { this.refreshCookieName = v; }
        public boolean isCookieSecure() { return cookieSecure; }
        public void setCookieSecure(boolean v) { this.cookieSecure = v; }
        public String getCookieSameSite() { return cookieSameSite; }
        public void setCookieSameSite(String v) { this.cookieSameSite = v; }
        public String getCookieDomain() { return cookieDomain; }
        public void setCookieDomain(String v) { this.cookieDomain = v; }
    }

    public static class Account {
        private Duration purgeDelay = Duration.ofMinutes(10);
        private Duration purgeInterval = Duration.ofMinutes(1);
        public Duration getPurgeDelay() { return purgeDelay; }
        public void setPurgeDelay(Duration v) { this.purgeDelay = v; }
        public Duration getPurgeInterval() { return purgeInterval; }
        public void setPurgeInterval(Duration v) { this.purgeInterval = v; }
    }

    public static class RateLimit {
        private boolean enabled = true;
        private int resourceCreatePerMinute = 30;
        private int semanticSearchPerMinute = 30;
        private int assistantPerMinute = 20;
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean v) { this.enabled = v; }
        public int getResourceCreatePerMinute() { return resourceCreatePerMinute; }
        public void setResourceCreatePerMinute(int v) { this.resourceCreatePerMinute = v; }
        public int getSemanticSearchPerMinute() { return semanticSearchPerMinute; }
        public void setSemanticSearchPerMinute(int v) { this.semanticSearchPerMinute = v; }
        public int getAssistantPerMinute() { return assistantPerMinute; }
        public void setAssistantPerMinute(int v) { this.assistantPerMinute = v; }
    }

    public static class Extraction {
        private String userAgent = "RecallBoxBot/1.0";
        private Duration connectTimeout = Duration.ofSeconds(5);
        private Duration readTimeout = Duration.ofSeconds(15);
        private int maxRedirects = 5;
        private long maxResponseBytes = 5L * 1024 * 1024;
        private int maxTextChars = 200_000;
        private String githubToken = "";
        private boolean allowPrivateAddresses = false;
        public String getUserAgent() { return userAgent; }
        public void setUserAgent(String v) { this.userAgent = v; }
        public Duration getConnectTimeout() { return connectTimeout; }
        public void setConnectTimeout(Duration v) { this.connectTimeout = v; }
        public Duration getReadTimeout() { return readTimeout; }
        public void setReadTimeout(Duration v) { this.readTimeout = v; }
        public int getMaxRedirects() { return maxRedirects; }
        public void setMaxRedirects(int v) { this.maxRedirects = v; }
        public long getMaxResponseBytes() { return maxResponseBytes; }
        public void setMaxResponseBytes(long v) { this.maxResponseBytes = v; }
        public int getMaxTextChars() { return maxTextChars; }
        public void setMaxTextChars(int v) { this.maxTextChars = v; }
        public String getGithubToken() { return githubToken; }
        public void setGithubToken(String v) { this.githubToken = v; }
        public boolean isAllowPrivateAddresses() { return allowPrivateAddresses; }
        public void setAllowPrivateAddresses(boolean v) { this.allowPrivateAddresses = v; }
    }

    public static class Processing {
        private boolean enabled = true;
        private Duration pollInterval = Duration.ofSeconds(2);
        private int workerThreads = 2;
        private int claimBatchSize = 4;
        private int maxAttempts = 4;
        private Duration lockTimeout = Duration.ofMinutes(10);
        private Duration backoffBase = Duration.ofSeconds(30);
        private Duration backoffMax = Duration.ofMinutes(15);
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean v) { this.enabled = v; }
        public Duration getPollInterval() { return pollInterval; }
        public void setPollInterval(Duration v) { this.pollInterval = v; }
        public int getWorkerThreads() { return workerThreads; }
        public void setWorkerThreads(int v) { this.workerThreads = v; }
        public int getClaimBatchSize() { return claimBatchSize; }
        public void setClaimBatchSize(int v) { this.claimBatchSize = v; }
        public int getMaxAttempts() { return maxAttempts; }
        public void setMaxAttempts(int v) { this.maxAttempts = v; }
        public Duration getLockTimeout() { return lockTimeout; }
        public void setLockTimeout(Duration v) { this.lockTimeout = v; }
        public Duration getBackoffBase() { return backoffBase; }
        public void setBackoffBase(Duration v) { this.backoffBase = v; }
        public Duration getBackoffMax() { return backoffMax; }
        public void setBackoffMax(Duration v) { this.backoffMax = v; }
    }

    public static class Chunking {
        private int maxChars = 2000;
        private int overlapChars = 200;
        private int maxChunksPerResource = 200;
        public int getMaxChars() { return maxChars; }
        public void setMaxChars(int v) { this.maxChars = v; }
        public int getOverlapChars() { return overlapChars; }
        public void setOverlapChars(int v) { this.overlapChars = v; }
        public int getMaxChunksPerResource() { return maxChunksPerResource; }
        public void setMaxChunksPerResource(int v) { this.maxChunksPerResource = v; }
    }

    public static class Search {
        private double semanticMinScore = 0.30;
        private int semanticMaxResults = 50;
        public double getSemanticMinScore() { return semanticMinScore; }
        public void setSemanticMinScore(double v) { this.semanticMinScore = v; }
        public int getSemanticMaxResults() { return semanticMaxResults; }
        public void setSemanticMaxResults(int v) { this.semanticMaxResults = v; }
    }

    public static class Assistant {
        private int topKChunks = 6;
        private int maxChunksPerResource = 2;
        private double minScore = 0.30;
        private int historyMessages = 6;
        private int maxQuestionChars = 10000;
        public int getTopKChunks() { return topKChunks; }
        public void setTopKChunks(int v) { this.topKChunks = v; }
        public int getMaxChunksPerResource() { return maxChunksPerResource; }
        public void setMaxChunksPerResource(int v) { this.maxChunksPerResource = v; }
        public double getMinScore() { return minScore; }
        public void setMinScore(double v) { this.minScore = v; }
        public int getHistoryMessages() { return historyMessages; }
        public void setHistoryMessages(int v) { this.historyMessages = v; }
        public int getMaxQuestionChars() { return maxQuestionChars; }
        public void setMaxQuestionChars(int v) { this.maxQuestionChars = v; }
    }

    public static class Ai {
        private String provider = "ollama";
        private final Gemini gemini = new Gemini();
        private final Ollama ollama = new Ollama();
        public String getProvider() { return provider; }
        public void setProvider(String v) { this.provider = v; }
        public Gemini getGemini() { return gemini; }
        public Ollama getOllama() { return ollama; }
        public TextModel activeSummary() {
            return "gemini".equalsIgnoreCase(provider) ? gemini.getSummary() : ollama.getSummary();
        }
    }

    public static class Ollama {
        private String baseUrl = "http://localhost:11434";
        private Duration connectTimeout = Duration.ofSeconds(5);
        private Duration readTimeout = Duration.ofSeconds(180);
        private Duration healthTimeout = Duration.ofSeconds(2);
        private final TextModel summary = new TextModel("qwen3.5:4b", 2048, 600);
        private final TextModel assistant = new TextModel("qwen3.5:4b", 4096, 600);
        private final EmbeddingModel embedding = new EmbeddingModel("nomic-embed-text", 768, 1200, 32);

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String v) { this.baseUrl = v; }
        public Duration getConnectTimeout() { return connectTimeout; }
        public void setConnectTimeout(Duration v) { this.connectTimeout = v; }
        public Duration getReadTimeout() { return readTimeout; }
        public void setReadTimeout(Duration v) { this.readTimeout = v; }
        public Duration getHealthTimeout() { return healthTimeout; }
        public void setHealthTimeout(Duration v) { this.healthTimeout = v; }
        public TextModel getSummary() { return summary; }
        public TextModel getAssistant() { return assistant; }
        public EmbeddingModel getEmbedding() { return embedding; }
        public boolean hasBaseUrl() { return baseUrl != null && !baseUrl.isBlank(); }
    }

    public static class Gemini {
        private String apiKey = "";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private Duration connectTimeout = Duration.ofSeconds(10);
        private Duration readTimeout = Duration.ofSeconds(120);
        private String structuredOutputStyle = "RESPONSE_FORMAT";
        private boolean structuredOutputFallback = true;
        private String embeddingRequestStyle = "EMBED_CONTENT_CONFIG";
        private final TextModel summary = new TextModel("gemini-3.5-flash-lite", 4096, 10);
        private final TextModel assistant = new TextModel("gemini-3.8-flash", 8192, 5);
        private final EmbeddingModel embedding = new EmbeddingModel();

        public String getApiKey() { return apiKey; }
        public void setApiKey(String v) { this.apiKey = v; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String v) { this.baseUrl = v; }
        public Duration getConnectTimeout() { return connectTimeout; }
        public void setConnectTimeout(Duration v) { this.connectTimeout = v; }
        public Duration getReadTimeout() { return readTimeout; }
        public void setReadTimeout(Duration v) { this.readTimeout = v; }
        public String getStructuredOutputStyle() { return structuredOutputStyle; }
        public void setStructuredOutputStyle(String v) { this.structuredOutputStyle = v; }
        public boolean isStructuredOutputFallback() { return structuredOutputFallback; }
        public void setStructuredOutputFallback(boolean v) { this.structuredOutputFallback = v; }
        public String getEmbeddingRequestStyle() { return embeddingRequestStyle; }
        public void setEmbeddingRequestStyle(String v) { this.embeddingRequestStyle = v; }
        public TextModel getSummary() { return summary; }
        public TextModel getAssistant() { return assistant; }
        public EmbeddingModel getEmbedding() { return embedding; }
        public boolean hasApiKey() { return apiKey != null && !apiKey.isBlank(); }
    }

    public static class TextModel {
        private String model;
        private int maxOutputTokens;
        private int requestsPerMinute;
        private int inputMaxChars = 60000;
        private String thinkingLevel = "";

        public TextModel() { }
        public TextModel(String model, int maxOutputTokens, int requestsPerMinute) {
            this.model = model;
            this.maxOutputTokens = maxOutputTokens;
            this.requestsPerMinute = requestsPerMinute;
        }
        public String getModel() { return model; }
        public void setModel(String v) { this.model = v; }
        public int getMaxOutputTokens() { return maxOutputTokens; }
        public void setMaxOutputTokens(int v) { this.maxOutputTokens = v; }
        public int getRequestsPerMinute() { return requestsPerMinute; }
        public void setRequestsPerMinute(int v) { this.requestsPerMinute = v; }
        public int getInputMaxChars() { return inputMaxChars; }
        public void setInputMaxChars(int v) { this.inputMaxChars = v; }
        public String getThinkingLevel() { return thinkingLevel; }
        public void setThinkingLevel(String v) { this.thinkingLevel = v; }
    }

    public static class EmbeddingModel {
        private String model = "gemini-embedding-001";
        private int dimensions = 1536;
        private int requestsPerMinute = 60;
        private int batchSize = 50;

        public EmbeddingModel() { }
        public EmbeddingModel(String model, int dimensions, int requestsPerMinute, int batchSize) {
            this.model = model;
            this.dimensions = dimensions;
            this.requestsPerMinute = requestsPerMinute;
            this.batchSize = batchSize;
        }
        public String getModel() { return model; }
        public void setModel(String v) { this.model = v; }
        public int getDimensions() { return dimensions; }
        public void setDimensions(int v) { this.dimensions = v; }
        public int getRequestsPerMinute() { return requestsPerMinute; }
        public void setRequestsPerMinute(int v) { this.requestsPerMinute = v; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int v) { this.batchSize = v; }
    }
}
