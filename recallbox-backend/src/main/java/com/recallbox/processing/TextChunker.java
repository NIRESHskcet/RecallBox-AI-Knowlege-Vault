package com.recallbox.processing;

import com.recallbox.config.AppProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Splits extracted text into overlapping chunks with exact source offsets. Chunks stay far below the embedding model's input limit
 * (2048 tokens for gemini-embedding-001; the default 2000 characters is roughly 500 tokens).
 */
@Component
public class TextChunker {

    public record Chunk(int index, String content, int start, int end) {
        public int tokenEstimate() { return Math.max(1, content.length() / 4); }
    }

    private final int maxChars;
    private final int overlap;
    private final int maxChunks;

    public TextChunker(AppProperties props) {
        this.maxChars = props.getChunking().getMaxChars();
        this.overlap = props.getChunking().getOverlapChars();
        this.maxChunks = props.getChunking().getMaxChunksPerResource();
    }

    public List<Chunk> chunk(String text) { return chunk(text, maxChars, overlap, maxChunks); }

    public static List<Chunk> chunk(String text, int maxChars, int overlap, int maxChunks) {
        if (maxChars < 50) throw new IllegalArgumentException("maxChars must be at least 50");
        if (overlap < 0 || overlap >= maxChars / 2) throw new IllegalArgumentException("overlap must be in [0, maxChars/2)");
        List<Chunk> out = new ArrayList<>();
        if (text == null) return out;
        int len = text.length();
        int start = 0;
        while (start < len && out.size() < maxChunks) {
            while (start < len && Character.isWhitespace(text.charAt(start))) start++;
            if (start >= len) break;
            int end = Math.min(len, start + maxChars);
            if (end < len) end = breakPoint(text, start, end);
            String content = text.substring(start, end).trim();
            if (!content.isEmpty()) out.add(new Chunk(out.size(), content, start, end));
            if (end >= len) break;
            int next = end - overlap;
            if (next <= start) next = end;
            // start the next chunk at a word boundary inside the overlap region
            if (next > start && next < end) {
                int sp = text.indexOf(' ', next);
                if (sp != -1 && sp < end) next = sp + 1;
            }
            start = next;
        }
        return out;
    }

    /** Prefer a paragraph break, then a line/sentence break, then a space, within the last half of the window. */
    private static int breakPoint(String text, int start, int end) {
        int minEnd = start + (end - start) / 2;
        int p = text.lastIndexOf("\n\n", end);
        if (p >= minEnd) return p;
        p = text.lastIndexOf('\n', end);
        if (p >= minEnd) return p;
        p = Math.max(text.lastIndexOf(". ", end), Math.max(text.lastIndexOf("? ", end), text.lastIndexOf("! ", end)));
        if (p >= minEnd) return p + 1;
        p = text.lastIndexOf(' ', end);
        if (p >= minEnd) return p;
        return end;
    }
}
