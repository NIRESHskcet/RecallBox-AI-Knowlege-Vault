package com.recallbox.processing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recallbox.processing.TextChunker.Chunk;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextChunkerTest {

    private static String paragraphs(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("Paragraph ").append(i).append(" talks about topic ").append(i).append(" with several descriptive words to take up space.\n\n");
        return sb.toString().trim();
    }

    @Test
    void emptyAndNullTextProduceNoChunks() {
        assertThat(TextChunker.chunk("", 500, 50, 10)).isEmpty();
        assertThat(TextChunker.chunk("   \n  ", 500, 50, 10)).isEmpty();
        assertThat(TextChunker.chunk(null, 500, 50, 10)).isEmpty();
    }

    @Test
    void shortTextIsOneChunk() {
        List<Chunk> chunks = TextChunker.chunk("Just a short note.", 500, 50, 10);
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).isEqualTo("Just a short note.");
        assertThat(chunks.get(0).index()).isZero();
    }

    @Test
    void chunksRespectMaxSizeAndCoverTheWholeText() {
        String text = paragraphs(60);
        List<Chunk> chunks = TextChunker.chunk(text, 400, 60, 1000);
        assertThat(chunks.size()).isGreaterThan(5);
        for (Chunk c : chunks) {
            assertThat(c.content().length()).isLessThanOrEqualTo(400);
            assertThat(text.substring(c.start(), c.end()).trim()).isEqualTo(c.content());
        }
        assertThat(chunks.get(chunks.size() - 1).end()).isEqualTo(text.length());
    }

    @Test
    void consecutiveChunksOverlapAndIndexesAreSequential() {
        List<Chunk> chunks = TextChunker.chunk(paragraphs(40), 400, 80, 1000);
        for (int i = 1; i < chunks.size(); i++) {
            assertThat(chunks.get(i).index()).isEqualTo(i);
            assertThat(chunks.get(i).start()).isLessThan(chunks.get(i - 1).end());
            assertThat(chunks.get(i).start()).isGreaterThan(chunks.get(i - 1).start());
        }
    }

    @Test
    void honoursMaxChunks() {
        assertThat(TextChunker.chunk(paragraphs(200), 300, 30, 7)).hasSize(7);
    }

    @Test
    void handlesTextWithoutAnyWhitespace() {
        List<Chunk> chunks = TextChunker.chunk("x".repeat(2500), 1000, 100, 50);
        assertThat(chunks).isNotEmpty();
        assertThat(chunks.get(chunks.size() - 1).end()).isEqualTo(2500);
    }

    @Test
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> TextChunker.chunk("abc", 10, 0, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TextChunker.chunk("abc", 500, 400, 5)).isInstanceOf(IllegalArgumentException.class);
    }
}
