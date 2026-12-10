package io.github.muszkarol.recanta.models.adapter.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.application.ModelClient.ChatMessage;
import io.github.muszkarol.recanta.models.application.ModelUnavailableException;
import io.github.muszkarol.recanta.models.domain.ModelHosting;
import io.github.muszkarol.recanta.models.domain.ModelKind;
import io.github.muszkarol.recanta.models.domain.ModelProtocol;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class ModelClientsTest {

    final StubModelServer stub = new StubModelServer(Map.of(
            "/api/embed", "{\"embeddings\":[[0.1,0.2],[0.3,0.4]]}",
            "/api/chat", "{\"message\":{\"role\":\"assistant\",\"content\":\"Czesc\"}}",
            "/v1/embeddings", "{\"data\":[{\"index\":1,\"embedding\":[2,2]},{\"index\":0,\"embedding\":[1,1]}]}",
            "/v1/chat/completions", "{\"choices\":[{\"message\":{\"content\":\"Hello\"}}]}",
            "/embed", "[[0.5,0.5]]",
            "/rerank", "[{\"index\":1,\"score\":0.9},{\"index\":0,\"score\":0.1}]"));
    final RestClient http = RestClient.create();

    @AfterEach
    void stop() {
        stub.close();
    }

    ModelSpec spec(ModelProtocol protocol, ModelKind kind, String path, String apiKey) {
        return new ModelSpec("m", kind, ModelHosting.LOCAL, protocol, URI.create(stub.url() + path), "provider-m",
                Classification.RESTRICTED, null, apiKey);
    }

    @Test
    void speaksOllama() {
        var client = new OllamaModelClient(http);

        assertThat(client.embed(spec(ModelProtocol.OLLAMA, ModelKind.EMBEDDING, "", null), List.of("a", "b")))
                .hasSize(2).last().satisfies(v -> assertThat(v).containsExactly(0.3f, 0.4f));
        assertThat(client.chat(spec(ModelProtocol.OLLAMA, ModelKind.CHAT, "/", null),
                List.of(new ChatMessage("user", "hej")), 0.1)).isEqualTo("Czesc");
        assertThat(stub.received.getLast().body()).contains("\"stream\":false").contains("\"model\":\"provider-m\"");
    }

    @Test
    void speaksOpenAiAndSendsTheKey() {
        var client = new OpenAiModelClient(http);

        assertThat(client.embed(spec(ModelProtocol.OPENAI, ModelKind.EMBEDDING, "/v1", "sk-test"), List.of("a", "b")))
                .extracting(v -> v[0]).containsExactly(1f, 2f);
        assertThat(client.chat(spec(ModelProtocol.OPENAI, ModelKind.CHAT, "/v1", "sk-test"),
                List.of(new ChatMessage("user", "hi")), null)).isEqualTo("Hello");
        assertThat(stub.received).allMatch(r -> r.authorization().equals("Bearer sk-test"));
    }

    @Test
    void speaksTei() {
        var client = new TeiModelClient(http);

        assertThat(client.embed(spec(ModelProtocol.TEI, ModelKind.EMBEDDING, "", null), List.of("a"))).hasSize(1);
        assertThat(client.rerank(spec(ModelProtocol.TEI, ModelKind.RERANK, "", null), "q", List.of("x", "y")))
                .containsExactly(0.1, 0.9);
    }

    @Test
    void reportsServerFailures() {
        var missing = new ModelSpec("m", ModelKind.EMBEDDING, ModelHosting.LOCAL, ModelProtocol.OLLAMA,
                URI.create(stub.url() + "/missing"), null, Classification.RESTRICTED, null, null);

        assertThatThrownBy(() -> new OllamaModelClient(http).embed(missing, List.of("a")))
                .isInstanceOf(ModelUnavailableException.class);
    }
}
