package io.github.muszkarol.recanta.revocations.adapter.http;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpWebhookTransportTest {

    HttpServer server;
    final AtomicReference<String> received = new AtomicReference<>();
    final HttpWebhookTransport transport = new HttpWebhookTransport(Duration.ofSeconds(2));

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", ex -> {
            received.set(ex.getRequestHeaders().getFirst("Recanta-Signature") + " "
                    + new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            ex.sendResponseHeaders(204, -1);
            ex.close();
        });
        server.createContext("/moved", ex -> {
            ex.getResponseHeaders().add("Location", "http://127.0.0.1:" + server.getAddress().getPort() + "/hook");
            ex.sendResponseHeaders(307, -1);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    URI url(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    @Test
    void postsTheBodyWithHeaders() {
        var response = transport.post(url("/hook"), Map.of("Recanta-Signature", "t=1,v1=ab"), "{}");

        assertThat(response.ok()).isTrue();
        assertThat(received.get()).isEqualTo("t=1,v1=ab {}");
    }

    @Test
    void doesNotFollowRedirects() {
        var response = transport.post(url("/moved"), Map.of(), "{}");

        assertThat(response.status()).isEqualTo(307);
        assertThat(response.ok()).isFalse();
        assertThat(received.get()).isNull();
    }

    @Test
    void reportsConnectionErrors() {
        server.stop(0);

        var response = transport.post(url("/hook"), Map.of(), "{}");

        assertThat(response.status()).isNull();
        assertThat(response.error()).isNotBlank();
    }
}
