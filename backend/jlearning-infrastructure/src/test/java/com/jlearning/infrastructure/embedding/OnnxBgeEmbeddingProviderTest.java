package com.jlearning.infrastructure.embedding;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Runs the real bge-small-en-v1.5 model. Skipped unless EMBEDDING_MODEL_DIR points at the model files
 * (scripts/download-embedding-model.sh), so {@code mvn verify} works without them.
 */
@EnabledIfEnvironmentVariable(named = "EMBEDDING_MODEL_DIR", matches = ".+")
class OnnxBgeEmbeddingProviderTest {

    private static OnnxBgeEmbeddingProvider provider;

    @BeforeAll
    static void load() {
        provider = new OnnxBgeEmbeddingProvider(Path.of(System.getenv("EMBEDDING_MODEL_DIR")),
                EmbeddingProperties.DEFAULT_MODEL_NAME, 2);
    }

    @AfterAll
    static void close() {
        provider.close();
    }

    @Test
    void produces384DimensionUnitVectors() {
        float[] v = provider.embedDocuments(List.of("Records in Java|A tour of records")).get(0);

        assertThat(provider.dimensions()).isEqualTo(384);
        assertThat(v).hasSize(384);
        assertThat(norm(v)).isCloseTo(1.0, within(1e-4));
    }

    @Test
    void isDeterministicAndBatchingDoesNotChangeTheResult() {
        String text = "Spring Boot|Auto-configuration explained";
        float[] alone = provider.embedDocuments(List.of(text)).get(0);
        List<float[]> batch = provider.embedDocuments(List.of("A much longer text that pads the batch out a lot "
                + "more than the other one does", text));

        assertThat(cosine(alone, batch.get(1))).isCloseTo(1.0, within(1e-4));
    }

    @Test
    void relatedConceptsAreCloserThanUnrelatedOnes() {
        float[] query = provider.embedQuery("dependency injection");
        List<float[]> docs = provider.embedDocuments(List.of(
                "Inversion of control containers|How Spring wires beans through constructors",
                "Sourdough baking|Feeding a starter and shaping a loaf"));

        // Reference values from the same files run through onnxruntime + tokenizers in Python.
        assertThat(cosine(query, docs.get(0))).isCloseTo(0.5828, within(1e-3));
        assertThat(cosine(query, docs.get(1))).isCloseTo(0.4981, within(1e-3));
        assertThat(cosine(query, docs.get(0))).isGreaterThan(cosine(query, docs.get(1)) + 0.05);
    }

    @Test
    void matchesTheReferenceClsPooledVector() {
        float[] v = provider.embedDocuments(List.of("Records in Java|A tour of records")).get(0);

        assertThat(v[0]).isCloseTo(-0.03750f, within(1e-4f));
        assertThat(v[1]).isCloseTo(0.02085f, within(1e-4f));
        assertThat(v[2]).isCloseTo(0.02176f, within(1e-4f));
        assertThat(v[3]).isCloseTo(-0.05790f, within(1e-4f));
        assertThat(v[4]).isCloseTo(-0.02542f, within(1e-4f));
    }

    @Test
    void truncatesVeryLongText() {
        String longText = "Title|" + "word ".repeat(5000);

        assertThat(provider.embedDocuments(List.of(longText)).get(0)).hasSize(384);
    }

    private static double norm(float[] v) {
        double s = 0;
        for (float x : v) {
            s += x * x;
        }
        return Math.sqrt(s);
    }

    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot / (norm(a) * norm(b));
    }
}
