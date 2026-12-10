package io.github.muszkarol.recanta.models.adapter.client;

import io.github.muszkarol.recanta.models.application.ModelClient;
import io.github.muszkarol.recanta.models.application.ModelUnavailableException;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/** Shared HTTP plumbing; subclasses map one wire protocol. */
abstract class HttpModelClient implements ModelClient {

    private final RestClient http;

    HttpModelClient(RestClient http) {
        this.http = http;
    }

    JsonNode post(ModelSpec model, String path, Object body) {
        String base = model.baseUrl().toString().replaceAll("/+$", "");
        try {
            JsonNode response = http.post().uri(base + path).contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> {
                        if (model.apiKey() != null && !model.apiKey().isBlank()) {
                            h.setBearerAuth(model.apiKey());
                        }
                    })
                    .body(body).retrieve().body(JsonNode.class);
            if (response == null) {
                throw new ModelUnavailableException("Model " + model.id() + " returned no body");
            }
            return response;
        } catch (RestClientException e) {
            throw new ModelUnavailableException("Model " + model.id() + " failed: " + e.getMessage(), e);
        }
    }

    static float[] vector(JsonNode values) {
        float[] v = new float[values.size()];
        for (int i = 0; i < v.length; i++) {
            v[i] = (float) values.get(i).asDouble();
        }
        return v;
    }

    static List<float[]> vectors(JsonNode arrays) {
        List<float[]> out = new ArrayList<>(arrays.size());
        arrays.forEach(a -> out.add(vector(a)));
        return out;
    }

    static ModelUnavailableException unsupported(ModelSpec model, String operation) {
        return new ModelUnavailableException(model.protocol() + " has no " + operation + " API (" + model.id() + ")");
    }
}
