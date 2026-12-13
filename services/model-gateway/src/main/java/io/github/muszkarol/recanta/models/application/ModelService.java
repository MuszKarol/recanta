package io.github.muszkarol.recanta.models.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.domain.ModelAccessException;
import io.github.muszkarol.recanta.models.domain.ModelCatalog;
import io.github.muszkarol.recanta.models.domain.ModelHosting;
import io.github.muszkarol.recanta.models.domain.ModelKind;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/** Routes model calls by the classification of the data they carry and audits denials and external calls. */
public class ModelService {

    public static final String INVOKE_SCOPE = "models:invoke";

    public record EmbeddingRequest(@Nullable String model, Classification classification, List<String> inputs) {}

    public record Embeddings(String model, int dimensions, List<float[]> vectors) {}

    public record RerankDocument(String text, Classification classification) {}

    /** {@code classification} covers the query; each document adds its own. */
    public record RerankRequest(@Nullable String model, Classification classification, String query,
            List<RerankDocument> documents) {}

    public record Ranking(String model, List<Double> scores) {}

    public record ChatRequest(@Nullable String model, Classification classification,
            List<ModelClient.ChatMessage> messages, @Nullable Double temperature) {}

    public record ChatReply(String model, String content) {}

    private final ModelCatalog catalog;
    private final GuardedModelInvoker invoker;
    private final AuditClient audit;
    private final Clock clock;
    private final int maxBatch;

    public ModelService(ModelCatalog catalog, GuardedModelInvoker invoker, AuditClient audit, Clock clock,
            int maxBatch) {
        this.catalog = catalog;
        this.invoker = invoker;
        this.audit = audit;
        this.clock = clock;
        this.maxBatch = maxBatch;
    }

    public List<ModelSpec> models(CallerContext caller) {
        requireScope(caller);
        return catalog.models();
    }

    public Embeddings embed(CallerContext caller, EmbeddingRequest request) {
        requireBatch(request.inputs().size());
        ModelSpec model = route(caller, ModelKind.EMBEDDING, request.model(), request.classification());
        List<float[]> vectors = call(caller, model, request.classification(),
                m -> invoker.embed(m, request.classification(), request.inputs()));
        if (vectors.size() != request.inputs().size()) {
            throw new IllegalStateException("Model " + model.id() + " returned " + vectors.size() + " vectors for "
                    + request.inputs().size() + " inputs");
        }
        int dimensions = vectors.isEmpty() ? 0 : vectors.getFirst().length;
        if (model.dimensions() != null && vectors.stream().anyMatch(v -> v.length != model.dimensions())) {
            throw new IllegalStateException("Model " + model.id() + " returned vectors of the wrong size");
        }
        return new Embeddings(model.id(), dimensions, vectors);
    }

    public Ranking rerank(CallerContext caller, RerankRequest request) {
        requireBatch(request.documents().size());
        Classification data = request.documents().stream().map(RerankDocument::classification)
                .reduce(request.classification(), (a, b) -> a.level() >= b.level() ? a : b);
        ModelSpec model = route(caller, ModelKind.RERANK, request.model(), data);
        List<String> texts = request.documents().stream().map(RerankDocument::text).toList();
        List<Double> scores = call(caller, model, data, m -> invoker.rerank(m, data, request.query(), texts));
        return new Ranking(model.id(), scores);
    }

    public ChatReply chat(CallerContext caller, ChatRequest request) {
        if (request.messages().isEmpty()) {
            throw new ModelAccessException(ModelAccessException.Code.INVALID, "At least one message is needed");
        }
        ModelSpec model = route(caller, ModelKind.CHAT, request.model(), request.classification());
        String content = call(caller, model, request.classification(),
                m -> invoker.chat(m, request.classification(), request.messages(), request.temperature()));
        return new ChatReply(model.id(), content);
    }

    private ModelSpec route(CallerContext caller, ModelKind kind, @Nullable String requested, Classification data) {
        requireScope(caller);
        try {
            return catalog.route(kind, requested, data);
        } catch (ModelAccessException e) {
            audit.record(new AuditEvent(clock.instant(), caller.tenantId(), "SERVICE", caller.agentId(),
                    "model.denied", "model", requested == null ? kind.name() : requested, "DENY", null,
                    Map.of("kind", kind.name(), "classification", data.name(), "code", e.code().name())));
            throw e;
        }
    }

    private <T> T call(CallerContext caller, ModelSpec model, Classification data, Function<ModelSpec, T> call) {
        if (model.hosting() == ModelHosting.EXTERNAL) {
            audit.record(new AuditEvent(clock.instant(), caller.tenantId(), "SERVICE", caller.agentId(),
                    "model.external_call", "model", model.id(), "ALLOW", null,
                    Map.of("kind", model.kind().name(), "classification", data.name())));
        }
        return call.apply(model);
    }

    private static void requireScope(CallerContext caller) {
        if (!caller.scopes().contains(INVOKE_SCOPE)) {
            throw new ModelAccessException(ModelAccessException.Code.FORBIDDEN, "Scope " + INVOKE_SCOPE
                    + " is required");
        }
    }

    private void requireBatch(int size) {
        if (size < 1 || size > maxBatch) {
            throw new ModelAccessException(ModelAccessException.Code.INVALID,
                    "A request carries 1 to " + maxBatch + " items");
        }
    }
}
