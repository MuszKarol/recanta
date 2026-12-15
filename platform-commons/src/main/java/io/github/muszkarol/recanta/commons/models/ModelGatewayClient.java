package io.github.muszkarol.recanta.commons.models;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Calls model-gateway, which picks a model allowed to see data of the given classification. */
public class ModelGatewayClient {

    record EmbeddingRequest(String model, Classification classification, List<String> inputs) {}

    record Embeddings(String model, int dimensions, List<float[]> vectors) {}

    private final RestClient http;

    /** @param http a client with the gateway base URL and a service token interceptor */
    public ModelGatewayClient(RestClient http) {
        this.http = http;
    }

    public List<float[]> embed(String model, Classification classification, List<String> inputs) {
        Embeddings result = http.post().uri("/api/models/embeddings").contentType(MediaType.APPLICATION_JSON)
                .body(new EmbeddingRequest(model, classification, inputs)).retrieve().body(Embeddings.class);
        if (result == null || result.vectors() == null || result.vectors().size() != inputs.size()) {
            throw new RestClientException("model-gateway returned no embeddings for " + inputs.size() + " inputs");
        }
        return result.vectors();
    }
}
