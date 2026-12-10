package io.github.muszkarol.recanta.models.adapter.client;

import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;

public class OllamaModelClient extends HttpModelClient {

    public OllamaModelClient(RestClient http) {
        super(http);
    }

    @Override
    public List<float[]> embed(ModelSpec model, List<String> inputs) {
        return vectors(post(model, "/api/embed", Map.of("model", model.providerModel(), "input", inputs))
                .path("embeddings"));
    }

    @Override
    public List<Double> rerank(ModelSpec model, String query, List<String> texts) {
        throw unsupported(model, "rerank");
    }

    @Override
    public String chat(ModelSpec model, List<ChatMessage> messages, @Nullable Double temperature) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model.providerModel());
        body.put("messages", messages);
        body.put("stream", false);
        if (temperature != null) {
            body.put("options", Map.of("temperature", temperature));
        }
        return post(model, "/api/chat", body).path("message").path("content").asString();
    }
}
