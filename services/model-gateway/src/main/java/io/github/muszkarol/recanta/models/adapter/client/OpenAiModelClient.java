package io.github.muszkarol.recanta.models.adapter.client;

import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** OpenAI-compatible servers such as vLLM; the base URL includes the version, for example {@code /v1}. */
public class OpenAiModelClient extends HttpModelClient {

    public OpenAiModelClient(RestClient http) {
        super(http);
    }

    @Override
    public List<float[]> embed(ModelSpec model, List<String> inputs) {
        JsonNode data = post(model, "/embeddings", Map.of("model", model.providerModel(), "input", inputs))
                .path("data");
        List<float[]> out = new ArrayList<>(inputs.size());
        for (int i = 0; i < data.size(); i++) {
            out.add(null);
        }
        data.forEach(d -> out.set(d.path("index").asInt(), vector(d.path("embedding"))));
        return out;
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
        if (temperature != null) {
            body.put("temperature", temperature);
        }
        return post(model, "/chat/completions", body).path("choices").path(0).path("message").path("content")
                .asString();
    }
}
