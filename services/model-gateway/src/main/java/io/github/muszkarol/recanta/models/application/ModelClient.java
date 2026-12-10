package io.github.muszkarol.recanta.models.application;

import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Talks to one kind of model server; it never decides whether a model may see the data. */
public interface ModelClient {

    record ChatMessage(String role, String content) {}

    List<float[]> embed(ModelSpec model, List<String> inputs);

    /** Scores in the order of {@code texts}. */
    List<Double> rerank(ModelSpec model, String query, List<String> texts);

    String chat(ModelSpec model, List<ChatMessage> messages, @Nullable Double temperature);
}
