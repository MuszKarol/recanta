package io.github.muszkarol.recanta.models.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.domain.ModelAccessException;
import io.github.muszkarol.recanta.models.domain.ModelCatalog;
import io.github.muszkarol.recanta.models.domain.ModelProtocol;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ModelServiceTest {

    final RecordingClient client = new RecordingClient();
    final List<AuditEvent> audited = new ArrayList<>();
    final ModelService service = new ModelService(
            new ModelCatalog(RestrictedDataStaysLocalTest.MODELS, RestrictedDataStaysLocalTest.LOCAL_HOSTS),
            new GuardedModelInvoker(Map.of(ModelProtocol.OLLAMA, client, ModelProtocol.OPENAI, client,
                    ModelProtocol.TEI, client)), audited::add, Clock.systemUTC(), 4);

    static CallerContext caller(String... scopes) {
        return new CallerContext("acme", "svc", null, "indexing-service", null, null, null, Set.of(scopes));
    }

    @Test
    void embedsWithTheRequestedLocalModel() {
        var result = service.embed(caller(ModelService.INVOKE_SCOPE), new ModelService.EmbeddingRequest("bge-m3",
                Classification.RESTRICTED, List.of("a", "b")));

        assertThat(result.model()).isEqualTo("bge-m3");
        assertThat(result.vectors()).hasSize(2);
        assertThat(result.dimensions()).isEqualTo(2);
        assertThat(audited).isEmpty();
    }

    @Test
    void auditsDenialsAndExternalCalls() {
        assertThatThrownBy(() -> service.chat(caller(ModelService.INVOKE_SCOPE), new ModelService.ChatRequest(
                "ext-chat", Classification.CONFIDENTIAL, List.of(new ModelClient.ChatMessage("user", "x")), null)))
                .isInstanceOf(ModelAccessException.class);
        service.chat(caller(ModelService.INVOKE_SCOPE), new ModelService.ChatRequest("ext-chat",
                Classification.PUBLIC, List.of(new ModelClient.ChatMessage("user", "x")), 0.2));

        assertThat(audited).extracting(AuditEvent::action).containsExactly("model.denied", "model.external_call");
        assertThat(audited.getFirst().attributes()).containsEntry("classification", "CONFIDENTIAL")
                .containsEntry("code", "MODEL_NOT_ALLOWED");
    }

    @Test
    void needsTheScopeAndASaneBatch() {
        assertThatThrownBy(() -> service.models(caller("agents:read"))).isInstanceOfSatisfying(
                ModelAccessException.class, e -> assertThat(e.code()).isEqualTo(ModelAccessException.Code.FORBIDDEN));
        assertThatThrownBy(() -> service.embed(caller(ModelService.INVOKE_SCOPE), new ModelService.EmbeddingRequest(
                null, Classification.PUBLIC, Collections.nCopies(5, "x")))).isInstanceOfSatisfying(
                ModelAccessException.class, e -> assertThat(e.code()).isEqualTo(ModelAccessException.Code.INVALID));
        assertThat(client.calls).isEmpty();
    }
}
