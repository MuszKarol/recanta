package io.github.muszkarol.recanta.retrieval.adapter.out.embedding;

import io.github.muszkarol.recanta.retrieval.application.port.out.QueryEmbedder;
import org.springframework.ai.embedding.EmbeddingModel;

/** Must use the same model as indexing-service, otherwise query and chunk vectors are not comparable. */
public class SpringAiQueryEmbedder implements QueryEmbedder {

    private final EmbeddingModel model;
    private final int dimensions;

    public SpringAiQueryEmbedder(EmbeddingModel model, int dimensions) {
        this.model = model;
        this.dimensions = dimensions;
    }

    @Override
    public float[] embed(String text) {
        float[] vector = model.embed(text);
        if (vector.length != dimensions) {
            throw new IllegalStateException("Embedding has " + vector.length + " dimensions, index expects "
                    + dimensions);
        }
        return vector;
    }
}
