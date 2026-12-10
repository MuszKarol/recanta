package io.github.muszkarol.recanta.models.adapter.client;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** A model server that answers each path with fixed JSON and records what it received. */
public final class StubModelServer implements AutoCloseable {

    public record Received(String path, String body, String authorization) {}

    private final HttpServer server;
    public final List<Received> received = new CopyOnWriteArrayList<>();

    public StubModelServer(Map<String, String> responses) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", ex -> {
            String path = ex.getRequestURI().getPath();
            received.add(new Received(path, new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                    String.valueOf(ex.getRequestHeaders().getFirst("Authorization"))));
            String body = responses.get(path);
            byte[] bytes = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(body == null ? 404 : 200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        server.start();
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
