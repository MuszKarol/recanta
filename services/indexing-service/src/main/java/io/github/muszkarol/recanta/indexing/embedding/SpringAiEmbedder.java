package io.github.muszkarol.recanta.indexing.embedding;

import java.util.List;
import org.springframework.ai.embedding.EmbeddingModel;

/** Local embedding model (Ollama in development, TEI or vLLM in production); no data leaves the cluster. */
public class SpringAiEmbedder implements Embedder {

    private final EmbeddingModel model;
    private final String modelName;
    private final int dimensions;

    public SpringAiEmbedder(EmbeddingModel model, String modelName, int dimensions) {
        this.model = model;
        this.modelName = modelName;
        this.dimensions = dimensions;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> vectors = model.embed(texts);
        for (float[] v : vectors) {
            if (v.length != dimensions) {
                throw new IllegalStateException("Model " + modelName + " returned " + v.length
                        + " dimensions, index expects " + dimensions);
            }
        }
        return vectors;
    }

    @Override
    public String modelName() {
        return modelName;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }
}
