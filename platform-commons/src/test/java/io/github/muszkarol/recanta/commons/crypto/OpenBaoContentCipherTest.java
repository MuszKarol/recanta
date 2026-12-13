package io.github.muszkarol.recanta.commons.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class OpenBaoContentCipherTest {

    HttpServer server;
    final List<String> paths = new ArrayList<>();
    final List<String> bodies = new ArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/transit/", ex -> {
            paths.add(ex.getRequestURI().getPath());
            bodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String json = ex.getRequestURI().getPath().contains("/encrypt/")
                    ? "{\"data\":{\"ciphertext\":\"vault:v1:abc\"}}"
                    : "{\"data\":{\"plaintext\":\"Y3plxZvEhw==\"}}";
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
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

    @Test
    void usesOneTransitKeyPerTenant() {
        OpenBaoContentCipher cipher = new OpenBaoContentCipher(RestClient.builder()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build(), "recanta-answers-");

        assertThat(cipher.encrypt("acme", "cześć")).isEqualTo("vault:v1:abc");
        assertThat(cipher.decrypt("acme", "vault:v1:abc")).isEqualTo("cześć");
        assertThat(paths).containsExactly("/v1/transit/encrypt/recanta-answers-acme",
                "/v1/transit/decrypt/recanta-answers-acme");
        assertThat(bodies.getFirst()).contains("\"plaintext\":\"Y3plxZvEhw==\"");
    }
}
