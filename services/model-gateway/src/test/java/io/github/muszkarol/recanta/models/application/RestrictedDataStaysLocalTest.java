package io.github.muszkarol.recanta.models.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.domain.ModelAccessException;
import io.github.muszkarol.recanta.models.domain.ModelCatalog;
import io.github.muszkarol.recanta.models.domain.ModelHosting;
import io.github.muszkarol.recanta.models.domain.ModelKind;
import io.github.muszkarol.recanta.models.domain.ModelProtocol;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * Roadmap gate for phase 2: Restricted data cannot reach an external model by any path. External models here are
 * misconfigured on purpose to claim Restricted, and are listed first.
 */
class RestrictedDataStaysLocalTest {

    static final List<String> LOCAL_HOSTS = List.of("localhost", ".svc");

    static ModelSpec spec(String id, ModelKind kind, ModelHosting hosting, ModelProtocol protocol, String url) {
        return new ModelSpec(id, kind, hosting, protocol, URI.create(url), null, Classification.RESTRICTED, null,
                null);
    }

    static final List<ModelSpec> MODELS = List.of(
            spec("ext-embed", ModelKind.EMBEDDING, ModelHosting.EXTERNAL, ModelProtocol.OPENAI, "https://a.example"),
            spec("ext-chat", ModelKind.CHAT, ModelHosting.EXTERNAL, ModelProtocol.OPENAI, "https://a.example"),
            spec("ext-rerank", ModelKind.RERANK, ModelHosting.EXTERNAL, ModelProtocol.TEI, "https://b.example"),
            spec("bge-m3", ModelKind.EMBEDDING, ModelHosting.LOCAL, ModelProtocol.OLLAMA, "http://localhost:11434"),
            spec("bielik", ModelKind.CHAT, ModelHosting.LOCAL, ModelProtocol.OPENAI, "http://vllm.models.svc/v1"),
            spec("reranker", ModelKind.RERANK, ModelHosting.LOCAL, ModelProtocol.TEI, "http://tei.models.svc"));

    final RecordingClient client = new RecordingClient();
    final GuardedModelInvoker invoker = new GuardedModelInvoker(Map.of(ModelProtocol.OLLAMA, client,
            ModelProtocol.OPENAI, client, ModelProtocol.TEI, client));
    final ModelService service = new ModelService(new ModelCatalog(MODELS, LOCAL_HOSTS), invoker, e -> {},
            Clock.systemUTC(), 16);
    final CallerContext caller = new CallerContext("acme", "svc", null, "retrieval-service", null, null, null,
            Set.of(ModelService.INVOKE_SCOPE));

    @Test
    void noRequestAboveInternalReachesAnExternalModel() {
        List<String> requested = new ArrayList<>(MODELS.stream().map(ModelSpec::id).toList());
        requested.add(null);
        for (Classification data : List.of(Classification.CONFIDENTIAL, Classification.RESTRICTED)) {
            for (String model : requested) {
                call(ModelKind.EMBEDDING, model, data);
                call(ModelKind.RERANK, model, data);
                call(ModelKind.CHAT, model, data);
            }
        }

        assertThat(client.calls).isNotEmpty().allMatch(id -> !id.startsWith("ext-"));
    }

    @Test
    void oneRestrictedDocumentKeepsARerankLocal() {
        var request = new ModelService.RerankRequest(null, Classification.PUBLIC, "refund period", List.of(
                new ModelService.RerankDocument("public text", Classification.PUBLIC),
                new ModelService.RerankDocument("restricted text", Classification.RESTRICTED)));

        assertThat(service.rerank(caller, request).model()).isEqualTo("reranker");
        assertThatThrownBy(() -> service.rerank(caller, new ModelService.RerankRequest("ext-rerank",
                Classification.PUBLIC, "q", request.documents()))).isInstanceOf(ModelAccessException.class);
    }

    @Test
    void theInvokerRefusesEvenWhenRoutingIsBypassed() {
        ModelSpec external = MODELS.getFirst();

        assertThatThrownBy(() -> invoker.embed(external, Classification.RESTRICTED, List.of("pesel 85010112345")))
                .isInstanceOfSatisfying(ModelAccessException.class,
                        e -> assertThat(e.code()).isEqualTo(ModelAccessException.Code.MODEL_NOT_ALLOWED));
        assertThat(client.calls).isEmpty();
    }

    @Test
    void internalDataMayUseTheConfiguredExternalModel() {
        assertThat(service.chat(caller, new ModelService.ChatRequest(null, Classification.INTERNAL,
                List.of(new ModelClient.ChatMessage("user", "hi")), null)).model()).isEqualTo("ext-chat");
    }

    private void call(ModelKind kind, @Nullable String model, Classification data) {
        try {
            switch (kind) {
                case EMBEDDING -> service.embed(caller, new ModelService.EmbeddingRequest(model, data, List.of("x")));
                case RERANK -> service.rerank(caller, new ModelService.RerankRequest(model, data, "q",
                        List.of(new ModelService.RerankDocument("doc", data))));
                case CHAT -> service.chat(caller, new ModelService.ChatRequest(model, data,
                        List.of(new ModelClient.ChatMessage("user", "x")), null));
            }
        } catch (ModelAccessException denied) {
            assertThat(denied.code()).isIn(ModelAccessException.Code.MODEL_NOT_ALLOWED,
                    ModelAccessException.Code.WRONG_KIND);
        }
    }
}
