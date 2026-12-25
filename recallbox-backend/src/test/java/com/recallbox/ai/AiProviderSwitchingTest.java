package com.recallbox.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recallbox.ai.gemini.GeminiClient;
import com.recallbox.ai.gemini.GeminiEmbeddingProvider;
import com.recallbox.ai.gemini.GeminiTextProvider;
import com.recallbox.ai.ollama.OllamaClient;
import com.recallbox.ai.ollama.OllamaEmbeddingProvider;
import com.recallbox.ai.ollama.OllamaTextProvider;
import com.recallbox.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class AiProviderSwitchingTest {

    @Configuration
    @EnableConfigurationProperties(AppProperties.class)
    static class SupportBeans {
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
        @Bean AiRateLimiter aiRateLimiter() { return new AiRateLimiter(); }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(
                    SupportBeans.class,
                    OllamaClient.class,
                    OllamaTextProvider.class,
                    OllamaEmbeddingProvider.class,
                    GeminiClient.class,
                    GeminiTextProvider.class,
                    GeminiEmbeddingProvider.class);

    @Test
    void loadsOllamaBeansByDefaultWhenProviderPropertyIsMissing() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(TextGenerationProvider.class);
            assertThat(ctx).hasSingleBean(EmbeddingProvider.class);
            assertThat(ctx.getBean(TextGenerationProvider.class)).isInstanceOf(OllamaTextProvider.class);
            assertThat(ctx.getBean(EmbeddingProvider.class)).isInstanceOf(OllamaEmbeddingProvider.class);
            assertThat(ctx).doesNotHaveBean(GeminiClient.class);
        });
    }

    @Test
    void loadsOllamaBeansExplicitly() {
        runner.withPropertyValues("recallbox.ai.provider=ollama").run(ctx -> {
            assertThat(ctx).hasSingleBean(TextGenerationProvider.class);
            assertThat(ctx).hasSingleBean(EmbeddingProvider.class);
            assertThat(ctx.getBean(TextGenerationProvider.class)).isInstanceOf(OllamaTextProvider.class);
            assertThat(ctx.getBean(EmbeddingProvider.class)).isInstanceOf(OllamaEmbeddingProvider.class);
            assertThat(ctx).doesNotHaveBean(GeminiClient.class);
        });
    }

    @Test
    void loadsGeminiBeansWhenProviderIsGemini() {
        runner.withPropertyValues("recallbox.ai.provider=gemini").run(ctx -> {
            assertThat(ctx).hasSingleBean(TextGenerationProvider.class);
            assertThat(ctx).hasSingleBean(EmbeddingProvider.class);
            assertThat(ctx.getBean(TextGenerationProvider.class)).isInstanceOf(GeminiTextProvider.class);
            assertThat(ctx.getBean(EmbeddingProvider.class)).isInstanceOf(GeminiEmbeddingProvider.class);
            assertThat(ctx).doesNotHaveBean(OllamaClient.class);
        });
    }
}
