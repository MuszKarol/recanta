package io.github.muszkarol.recanta.indexing.embedding;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.models.ModelGatewayClient;
import java.util.List;

/** Embeds through model-gateway, which keeps chunks of each classification on models allowed to see them. */
public class GatewayEmbedder implements Embedder {

    private final ModelGatewayClient gateway;
    private final String modelName;
    private final int dimensions;

    public GatewayEmbedder(ModelGatewayClient gateway, String modelName, int dimensions) {
        this.gateway = gateway;
        this.modelName = modelName;
        this.dimensions = dimensions;
    }

    @Override
    public List<float[]> embed(List<String> texts, Classification classification) {
        List<float[]> vectors = gateway.embed(modelName, classification, texts);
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
