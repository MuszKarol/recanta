package io.github.muszkarol.recanta.models.application;

import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Records which models were actually called. */
class RecordingClient implements ModelClient {

    final List<String> calls = new ArrayList<>();

    @Override
    public List<float[]> embed(ModelSpec model, List<String> inputs) {
        calls.add(model.id());
        return inputs.stream().map(i -> new float[] {1, 0}).toList();
    }

    @Override
    public List<Double> rerank(ModelSpec model, String query, List<String> texts) {
        calls.add(model.id());
        return texts.stream().map(t -> (double) t.length()).toList();
    }

    @Override
    public String chat(ModelSpec model, List<ChatMessage> messages, @Nullable Double temperature) {
        calls.add(model.id());
        return "ok from " + model.id();
    }
}
