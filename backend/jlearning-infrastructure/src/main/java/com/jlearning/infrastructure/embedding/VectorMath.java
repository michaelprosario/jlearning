package com.jlearning.infrastructure.embedding;

import java.util.List;

/** Similarity arithmetic for {@link ExactVectorSearch}. */
final class VectorMath {

    private VectorMath() {
    }

    /** Cosine similarity, -1 to 1. Zero vectors have similarity 0. */
    static double cosine(float[] a, List<? extends Number> b) {
        if (a.length != b.size()) {
            throw new IllegalArgumentException("Vectors have different lengths: " + a.length + " and " + b.size());
        }
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < a.length; i++) {
            double x = a[i];
            double y = b.get(i).doubleValue();
            dot += x * y;
            na += x * x;
            nb += y * y;
        }
        return na == 0 || nb == 0 ? 0 : dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    /** The score Atlas Vector Search reports for cosine similarity, {@code (1 + cosine) / 2}: 0 to 1. */
    static double atlasScore(double cosine) {
        return (1 + cosine) / 2;
    }
}
