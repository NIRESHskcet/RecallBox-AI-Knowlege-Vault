package com.recallbox.ai;

import java.util.List;

/** Embedding abstraction. Returned vectors are always L2-normalized and exactly {@link #dimensions()} long. */
public interface EmbeddingProvider {

    String modelName();

    int dimensions();

    boolean isConfigured();

    /** Embeds a search query / question (retrieval-query task type). */
    float[] embedQuery(String text);

    /** Embeds document chunks (retrieval-document task type); output order matches input order. */
    List<float[]> embedDocuments(List<String> texts);
}
