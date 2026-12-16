package io.github.muszkarol.recanta.commons.models;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import io.github.muszkarol.recanta.commons.context.Classification;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class ModelGatewayClientTest {

    HttpServer server;
    final AtomicReference<String> request = new AtomicReference<>();
    final AtomicReference<String> response = new AtomicReference<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/models/embeddings", ex -> {
            request.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = response.get().getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    ModelGatewayClient client() {
        return new ModelGatewayClient(RestClient.builder()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build());
    }

    @Test
    void sendsTheClassificationWithTheInputs() {
        response.set("{\"model\":\"bge-m3\",\"dimensions\":2,\"vectors\":[[0.6,0.8],[1,0]]}");

        List<float[]> vectors = client().embed("bge-m3", Classification.RESTRICTED, List.of("a", "b"));

        assertThat(vectors).hasSize(2).first().satisfies(v -> assertThat(v).containsExactly(0.6f, 0.8f));
        assertThat(request.get()).contains("\"classification\":\"RESTRICTED\"").contains("\"model\":\"bge-m3\"");
    }

    @Test
    void rejectsShortAnswers() {
        response.set("{\"model\":\"bge-m3\",\"dimensions\":2,\"vectors\":[[1,0]]}");

        assertThatThrownBy(() -> client().embed("bge-m3", Classification.PUBLIC, List.of("a", "b")))
                .isInstanceOf(RestClientException.class);
    }
}
