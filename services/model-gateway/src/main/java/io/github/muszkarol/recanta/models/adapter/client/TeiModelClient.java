package io.github.muszkarol.recanta.models.adapter.client;

import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;

/** Hugging Face Text Embeddings Inference; one server hosts one model, so the model name is not sent. */
public class TeiModelClient extends HttpModelClient {

    public TeiModelClient(RestClient http) {
        super(http);
    }

    @Override
    public List<float[]> embed(ModelSpec model, List<String> inputs) {
        return vectors(post(model, "/embed", Map.of("inputs", inputs)));
    }

    @Override
    public List<Double> rerank(ModelSpec model, String query, List<String> texts) {
        List<Double> scores = new ArrayList<>(Collections.nCopies(texts.size(), 0.0));
        post(model, "/rerank", Map.of("query", query, "texts", texts))
                .forEach(r -> scores.set(r.path("index").asInt(), r.path("score").asDouble()));
        return scores;
    }

    @Override
    public String chat(ModelSpec model, List<ChatMessage> messages, @Nullable Double temperature) {
        throw unsupported(model, "chat");
    }
}
