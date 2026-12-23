package io.github.muszkarol.recanta.models.application;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.domain.ModelAccessException;
import io.github.muszkarol.recanta.models.domain.ModelProtocol;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The only way to reach a model client. It checks the classification again right before the call, so a routing
 * bug or a new code path cannot send Restricted data to an external model.
 */
public class GuardedModelInvoker {

    private final Map<ModelProtocol, ModelClient> clients;

    public GuardedModelInvoker(Map<ModelProtocol, ModelClient> clients) {
        this.clients = new EnumMap<>(clients);
    }

    public List<float[]> embed(ModelSpec model, Classification data, List<String> inputs) {
        return guarded(model, data, () -> client(model).embed(model, inputs));
    }

    public List<Double> rerank(ModelSpec model, Classification data, String query, List<String> texts) {
        return guarded(model, data, () -> client(model).rerank(model, query, texts));
    }

    public String chat(ModelSpec model, Classification data, List<ModelClient.ChatMessage> messages,
            @Nullable Double temperature) {
        return guarded(model, data, () -> client(model).chat(model, messages, temperature));
    }

    private static <T> T guarded(ModelSpec model, Classification data, Supplier<T> call) {
        if (!model.accepts(data)) {
            throw new ModelAccessException(ModelAccessException.Code.MODEL_NOT_ALLOWED,
                    "Model " + model.id() + " may not process " + data + " data");
        }
        return call.get();
    }

    private ModelClient client(ModelSpec model) {
        ModelClient client = clients.get(model.protocol());
        if (client == null) {
            throw new IllegalStateException("No client for protocol " + model.protocol());
        }
        return client;
    }
}
