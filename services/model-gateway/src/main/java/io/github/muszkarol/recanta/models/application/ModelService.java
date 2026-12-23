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
import java.util.ArrayList;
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
    private final EmbeddingCache cache;
    private final Classification maxCached;

    public ModelService(ModelCatalog catalog, GuardedModelInvoker invoker, AuditClient audit, Clock clock,
            int maxBatch) {
        this(catalog, invoker, audit, clock, maxBatch, EmbeddingCache.NONE, Classification.PUBLIC);
    }

    /** {@code maxCached} is the highest classification whose vectors may be kept in {@code cache}. */
    public ModelService(ModelCatalog catalog, GuardedModelInvoker invoker, AuditClient audit, Clock clock,
            int maxBatch, EmbeddingCache cache, Classification maxCached) {
        this.catalog = catalog;
        this.invoker = invoker;
        this.audit = audit;
        this.clock = clock;
        this.maxBatch = maxBatch;
        this.cache = cache;
        this.maxCached = maxCached;
    }

    public List<ModelSpec> models(CallerContext caller) {
        requireScope(caller);
        return catalog.models();
    }

    public Embeddings embed(CallerContext caller, EmbeddingRequest request) {
        requireBatch(request.inputs().size());
        ModelSpec model = route(caller, ModelKind.EMBEDDING, request.model(), request.classification());
        boolean cacheable = request.classification().level() <= maxCached.level();
        List<float[]> vectors = cacheable ? embedThroughCache(caller, model, request)
                : embedNow(caller, model, request.classification(), request.inputs());
        requireDimensions(model, vectors);
        return new Embeddings(model.id(), vectors.isEmpty() ? 0 : vectors.getFirst().length, vectors);
    }

    private static void requireDimensions(ModelSpec model, List<float[]> vectors) {
        if (model.dimensions() != null && vectors.stream().anyMatch(v -> v.length != model.dimensions())) {
            throw new IllegalStateException("Model " + model.id() + " returned vectors of the wrong size");
        }
        int first = vectors.isEmpty() ? 0 : vectors.getFirst().length;
        if (vectors.stream().anyMatch(v -> v.length != first)) {
            throw new IllegalStateException("Model " + model.id() + " returned vectors of different sizes");
        }
    }

    private List<float[]> embedThroughCache(CallerContext caller, ModelSpec model, EmbeddingRequest request) {
        List<String> inputs = request.inputs();
        List<float @Nullable []> cached = new ArrayList<>(cache.get(caller.tenantId(), model.id(), inputs));
        List<String> missing = new ArrayList<>();
        for (int i = 0; i < inputs.size(); i++) {
            float @Nullable [] hit = cached.get(i);
            if (hit == null || model.dimensions() != null && hit.length != model.dimensions()) {
                cached.set(i, null);
                missing.add(inputs.get(i));
            }
        }
        List<float[]> computed = missing.isEmpty() ? List.of()
                : embedNow(caller, model, request.classification(), missing);
        List<float[]> vectors = new ArrayList<>(inputs.size());
        int next = 0;
        for (float @Nullable [] hit : cached) {
            vectors.add(hit != null ? hit : computed.get(next++));
        }
        if (vectors.stream().map(v -> v.length).distinct().count() > 1) {
            // Entries from before the model changed its output size.
            vectors = embedNow(caller, model, request.classification(), inputs);
            cache.put(caller.tenantId(), model.id(), inputs, vectors);
        } else if (!computed.isEmpty()) {
            cache.put(caller.tenantId(), model.id(), missing, computed);
        }
        return vectors;
    }

    private List<float[]> embedNow(CallerContext caller, ModelSpec model, Classification data, List<String> inputs) {
        List<float[]> vectors = call(caller, model, data, m -> invoker.embed(m, data, inputs));
        if (vectors.size() != inputs.size()) {
            throw new IllegalStateException("Model " + model.id() + " returned " + vectors.size() + " vectors for "
                    + inputs.size() + " inputs");
        }
        requireDimensions(model, vectors);
        return vectors;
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
