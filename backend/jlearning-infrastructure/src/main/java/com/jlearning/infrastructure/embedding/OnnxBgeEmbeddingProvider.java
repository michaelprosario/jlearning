package com.jlearning.infrastructure.embedding;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.jlearning.core.embedding.port.EmbeddingProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code BAAI/bge-small-en-v1.5} run in-process with ONNX Runtime (ING-05; docs/semanticSearch.md §8.1).
 * Tokenizes with the model's own {@code tokenizer.json}, truncating at 512 tokens, runs the model,
 * takes the {@code [CLS]} token's hidden state (bge is trained for CLS pooling, not mean pooling) and
 * L2-normalises it, so cosine similarity and dot product agree.
 *
 * <p>Short search queries get the instruction bge's model card recommends for retrieval; documents
 * don't. The session and tokenizer are thread-safe and loaded once.
 */
public class OnnxBgeEmbeddingProvider implements EmbeddingProvider, AutoCloseable {

    /** bge's retrieval instruction for queries (model card, "Usage"). */
    public static final String QUERY_INSTRUCTION = "Represent this sentence for searching relevant passages: ";
    static final int MAX_TOKENS = 512;

    private static final Logger log = LoggerFactory.getLogger(OnnxBgeEmbeddingProvider.class);

    private final String model;
    private final OrtEnvironment environment;
    private final OrtSession session;
    private final HuggingFaceTokenizer tokenizer;
    private final boolean needsTokenTypes;
    private final int dimensions;

    /** @throws IllegalStateException if the model files are missing or can't be loaded */
    public OnnxBgeEmbeddingProvider(Path modelDir, String model, int threads) {
        this.model = model;
        Path modelFile = modelDir.resolve("model.onnx");
        Path tokenizerFile = modelDir.resolve("tokenizer.json");
        for (Path file : List.of(modelFile, tokenizerFile)) {
            if (!Files.isRegularFile(file)) {
                throw new IllegalStateException("Embedding model file " + file + " is missing. Set EMBEDDING_MODEL_DIR "
                        + "to a directory with model.onnx and tokenizer.json (scripts/download-embedding-model.sh), "
                        + "or set EMBEDDING_ENABLED=false.");
            }
        }
        long started = System.nanoTime();
        try {
            tokenizer = HuggingFaceTokenizer.builder()
                    .optTokenizerPath(tokenizerFile)
                    .optMaxLength(MAX_TOKENS)
                    .optTruncation(true)
                    .optPadding(true)
                    .optAddSpecialTokens(true)
                    .build();
            environment = OrtEnvironment.getEnvironment();
            try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
                options.setIntraOpNumThreads(threads);
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
                session = environment.createSession(modelFile.toString(), options);
            }
            needsTokenTypes = session.getInputNames().contains("token_type_ids");
            dimensions = embed(List.of("warm-up")).get(0).length;
        } catch (IOException | OrtException | RuntimeException e) {
            throw new IllegalStateException("Could not load the embedding model from " + modelDir + ": "
                    + e.getMessage(), e);
        }
        log.info("Embedding model {} loaded from {} in {} ms ({} dimensions, {} threads)", model, modelDir,
                (System.nanoTime() - started) / 1_000_000, dimensions, threads);
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public List<float[]> embedDocuments(List<String> texts) {
        return embed(texts);
    }

    @Override
    public float[] embedQuery(String query) {
        return embed(List.of(QUERY_INSTRUCTION + query)).get(0);
    }

    private List<float[]> embed(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        Encoding[] encodings = tokenizer.batchEncode(texts);
        int batch = encodings.length;
        int length = encodings[0].getIds().length; // padded to the longest text in the batch
        long[][] ids = new long[batch][];
        long[][] mask = new long[batch][];
        long[][] types = new long[batch][];
        for (int i = 0; i < batch; i++) {
            ids[i] = fit(encodings[i].getIds(), length);
            mask[i] = fit(encodings[i].getAttentionMask(), length);
            types[i] = fit(encodings[i].getTypeIds(), length);
        }
        Map<String, OnnxTensor> inputs = new HashMap<>();
        try {
            inputs.put("input_ids", OnnxTensor.createTensor(environment, ids));
            inputs.put("attention_mask", OnnxTensor.createTensor(environment, mask));
            if (needsTokenTypes) {
                inputs.put("token_type_ids", OnnxTensor.createTensor(environment, types));
            }
            try (OrtSession.Result result = session.run(inputs)) {
                float[][][] hidden = (float[][][]) result.get(0).getValue(); // last_hidden_state [batch, tokens, dims]
                List<float[]> vectors = new ArrayList<>(batch);
                for (float[][] tokens : hidden) {
                    vectors.add(normalize(tokens[0].clone())); // [CLS]
                }
                return vectors;
            }
        } catch (OrtException e) {
            throw new IllegalStateException("The embedding model failed: " + e.getMessage(), e);
        } finally {
            inputs.values().forEach(OnnxTensor::close);
        }
    }

    private static long[] fit(long[] values, int length) {
        if (values.length == length) {
            return values;
        }
        long[] fitted = new long[length];
        System.arraycopy(values, 0, fitted, 0, Math.min(values.length, length));
        return fitted;
    }

    static float[] normalize(float[] vector) {
        double sum = 0;
        for (float v : vector) {
            sum += (double) v * v;
        }
        double norm = Math.sqrt(sum);
        if (norm > 0) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] = (float) (vector[i] / norm);
            }
        }
        return vector;
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (OrtException e) {
            log.debug("Closing the embedding model session failed", e);
        }
        tokenizer.close();
    }
}
