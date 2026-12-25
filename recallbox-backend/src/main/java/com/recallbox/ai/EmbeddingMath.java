package com.recallbox.ai;

/** Vector helpers. Gemini returns pre-normalized vectors only at full size; reduced-dimension vectors must be normalized by us. */
public final class EmbeddingMath {

    private EmbeddingMath() { }

    /** Returns a new unit-length vector. Throws if the vector is empty, contains non-finite values or has zero length. */
    public static float[] l2Normalize(float[] v) {
        if (v == null || v.length == 0) throw new IllegalArgumentException("Cannot normalize an empty vector");
        double sum = 0;
        for (float x : v) {
            if (!Float.isFinite(x)) throw new IllegalArgumentException("Vector contains a non-finite value");
            sum += (double) x * x;
        }
        double norm = Math.sqrt(sum);
        if (norm == 0.0) throw new IllegalArgumentException("Cannot normalize a zero vector");
        float[] out = new float[v.length];
        for (int i = 0; i < v.length; i++) out[i] = (float) (v[i] / norm);
        return out;
    }

    public static double norm(float[] v) {
        double sum = 0;
        for (float x : v) sum += (double) x * x;
        return Math.sqrt(sum);
    }
}
