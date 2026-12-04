package com.jlearning.core.support;

import com.jlearning.core.embedding.port.EmbeddingProvider;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A deterministic 4-dimension "model": each text gets a vector derived from its hash. Records every
 * call so tests can check the model was (or wasn't) asked.
 */
public class FakeEmbeddingProvider implements EmbeddingProvider {

    public static final String MODEL = "fake-model@1";
    public static final int DIMENSIONS = 4;

    public final List<List<String>> documentCalls = new ArrayList<>();
    public final List<String> queryCalls = new ArrayList<>();
    /** Texts containing any of these fail to embed. */
    public final Set<String> failingFragments = new HashSet<>();
    public boolean enabled = true;
    public String model = MODEL;

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String model() {
        return enabled ? model : null;
    }

    @Override
    public int dimensions() {
        return enabled ? DIMENSIONS : 0;
    }

    @Override
    public List<float[]> embedDocuments(List<String> texts) {
        documentCalls.add(List.copyOf(texts));
        List<float[]> vectors = new ArrayList<>();
        for (String text : texts) {
            if (failingFragments.stream().anyMatch(text::contains)) {
                throw new IllegalStateException("model failed on \"" + text + "\"");
            }
            vectors.add(vectorFor(text));
        }
        return vectors;
    }

    @Override
    public float[] embedQuery(String query) {
        queryCalls.add(query);
        return vectorFor(query);
    }

    public int documentsEmbedded() {
        return documentCalls.stream().mapToInt(List::size).sum();
    }

    public static float[] vectorFor(String text) {
        int h = text.hashCode();
        return new float[] {(h & 0xFF) / 255f, ((h >> 8) & 0xFF) / 255f, ((h >> 16) & 0xFF) / 255f, 1f};
    }
}
