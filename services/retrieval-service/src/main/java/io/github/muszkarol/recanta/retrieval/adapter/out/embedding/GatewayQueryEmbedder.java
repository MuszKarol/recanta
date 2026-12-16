package io.github.muszkarol.recanta.retrieval.adapter.out.embedding;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.models.ModelGatewayClient;
import io.github.muszkarol.recanta.retrieval.application.port.out.QueryEmbedder;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.util.List;
import org.springframework.web.client.RestClientException;

/**
 * Must use the same model as indexing-service, otherwise query and chunk vectors are not comparable. Queries are
 * free text from agents and users, so they are treated as Restricted and stay on local models.
 */
public class GatewayQueryEmbedder implements QueryEmbedder {

    private final ModelGatewayClient gateway;
    private final String model;
    private final int dimensions;

    public GatewayQueryEmbedder(ModelGatewayClient gateway, String model, int dimensions) {
        this.gateway = gateway;
        this.model = model;
        this.dimensions = dimensions;
    }

    @Override
    public float[] embed(String text) {
        float[] vector;
        try {
            vector = gateway.embed(model, Classification.RESTRICTED, List.of(text)).getFirst();
        } catch (RestClientException e) {
            throw new RetrievalDenied(DenialReason.EMBEDDING_UNAVAILABLE, "Embedding model unavailable", e);
        }
        if (vector.length != dimensions) {
            throw new IllegalStateException("Embedding has " + vector.length + " dimensions, index expects "
                    + dimensions);
        }
        return vector;
    }
}
