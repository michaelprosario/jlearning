package com.jlearning.infrastructure.embedding;

import com.jlearning.core.embedding.port.VectorSearch;
import org.bson.Document;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class EmbeddingAdaptersTest {

    @Test
    void cosineAndAtlasScore() {
        assertThat(VectorMath.cosine(new float[] {1, 0}, List.of(1.0, 0.0))).isCloseTo(1.0, within(1e-9));
        assertThat(VectorMath.cosine(new float[] {1, 0}, List.of(0.0, 2.0))).isCloseTo(0.0, within(1e-9));
        assertThat(VectorMath.cosine(new float[] {1, 0}, List.of(-3.0, 0.0))).isCloseTo(-1.0, within(1e-9));
        assertThat(VectorMath.cosine(new float[] {0, 0}, List.of(1.0, 0.0))).isZero();
        assertThat(VectorMath.atlasScore(1)).isEqualTo(1);
        assertThat(VectorMath.atlasScore(-1)).isEqualTo(0);
        assertThatThrownBy(() -> VectorMath.cosine(new float[] {1}, List.of(1.0, 2.0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void normalizeGivesAUnitVector() {
        assertThat(OnnxBgeEmbeddingProvider.normalize(new float[] {3, 4})).containsExactly(0.6f, 0.8f);
        assertThat(OnnxBgeEmbeddingProvider.normalize(new float[] {0, 0})).containsExactly(0f, 0f);
    }

    @Test
    void atlasPipelinePreFiltersOnModelAndSourceThenDropsHiddenItems() {
        UUID source = UUID.randomUUID();

        List<Document> stages = AtlasVectorSearch.pipeline(new float[] {0.5f, 0.25f}, "m@1", 10,
                new VectorSearch.VectorFilter(source, false), "vx");

        Document search = stages.get(0).get("$vectorSearch", Document.class);
        assertThat(search.getString("index")).isEqualTo("vx");
        assertThat(search.getString("path")).isEqualTo("vector");
        assertThat(search.getList("queryVector", Double.class)).containsExactly(0.5, 0.25);
        assertThat(search.getInteger("limit")).isEqualTo(30);
        assertThat(search.getInteger("numCandidates")).isEqualTo(200);
        assertThat(search.get("filter", Document.class)).isEqualTo(new Document("model", "m@1").append("sourceId", source));
        assertThat(stages).extracting(d -> d.keySet().iterator().next())
                .containsExactly("$vectorSearch", "$project", "$lookup", "$match", "$project", "$limit");
        assertThat(stages.get(3).get("$match", Document.class))
                .isEqualTo(new Document("item.visibility", "VISIBLE").append("item.sourceActive", true));
        assertThat(stages.get(5).getInteger("$limit")).isEqualTo(10);
    }

    @Test
    void atlasPipelineWithHiddenItemsSkipsTheJoinAndCapsCandidates() {
        List<Document> stages = AtlasVectorSearch.pipeline(new float[] {1f}, "m@1", 50,
                new VectorSearch.VectorFilter(null, true), "vx");

        Document search = stages.get(0).get("$vectorSearch", Document.class);
        assertThat(search.get("filter", Document.class)).isEqualTo(new Document("model", "m@1"));
        assertThat(search.getInteger("numCandidates")).isEqualTo(1000);
        assertThat(search.getInteger("limit")).isEqualTo(150);
        assertThat(stages).extracting(d -> d.keySet().iterator().next())
                .containsExactly("$vectorSearch", "$project", "$limit");
    }

    @Test
    void vectorIndexDefinitionAndExistingDimensions() {
        Document definition = VectorSearchIndexInitializer.definition(384);

        assertThat(definition.getList("fields", Document.class)).containsExactly(
                new Document("type", "vector").append("path", "vector").append("numDimensions", 384)
                        .append("similarity", "cosine"),
                new Document("type", "filter").append("path", "model"),
                new Document("type", "filter").append("path", "sourceId"));
        assertThat(VectorSearchIndexInitializer.dimensionsOf(new Document("latestDefinition", definition)))
                .isEqualTo(384);
        assertThat(VectorSearchIndexInitializer.dimensionsOf(new Document())).isNull();
    }

    @Test
    void propertiesDefaults() {
        EmbeddingProperties p = new EmbeddingProperties(null, null, null, null, null, null, null, null);

        assertThat(p.enabled()).isFalse();
        assertThat(p.modelDir()).isEqualTo(Path.of("/app/models/bge-small-en-v1.5"));
        assertThat(p.modelName()).isEqualTo("BAAI/bge-small-en-v1.5@5c38ec7");
        assertThat(p.batchSize()).isEqualTo(32);
        assertThat(p.maxItemsPerRun()).isEqualTo(5000);
        assertThat(p.threads()).isPositive();
        assertThat(p.search().mode()).isEqualTo(EmbeddingProperties.SearchMode.ATLAS);
        assertThat(p.search().indexName()).isEqualTo("vx_content_item_embeddings");
    }

    @Test
    void missingModelFilesFailWithAHelpfulMessage() {
        assertThatThrownBy(() -> new OnnxBgeEmbeddingProvider(Path.of("/nonexistent"), "m", 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("/nonexistent/model.onnx is missing")
                .hasMessageContaining("EMBEDDING_ENABLED=false");
    }
}
