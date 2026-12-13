package io.github.muszkarol.recanta.commons.authz;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class OpenFgaRelationsTest {

    HttpServer server;
    final List<String> bodies = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/stores/st_1/write", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, 2);
            exchange.getResponseBody().write("{}".getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    OpenFgaRelations relations() {
        return new OpenFgaRelations(RestClient.builder().baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                .build(), "st_1", null, Clock.systemUTC());
    }

    @Test
    void writesAndDeletesAreIdempotent() {
        Instant expiry = Instant.parse("2030-01-01T00:00:00Z");
        relations().write(List.of(new RelationTuple("agent:bot", "consumer", "space:spc_1", expiry)));
        relations().delete(List.of(RelationTuple.of("agent:bot", "consumer", "space:spc_1")));

        assertThat(bodies).hasSize(2);
        assertThat(bodies.get(0)).contains("\"on_duplicate\":\"ignore\"").contains("\"expires_at\":\"" + expiry + "\"");
        assertThat(bodies.get(1)).contains("\"on_missing\":\"ignore\"").doesNotContain("condition");
    }
}
