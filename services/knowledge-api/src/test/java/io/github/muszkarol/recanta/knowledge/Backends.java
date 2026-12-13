package io.github.muszkarol.recanta.knowledge;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

/** One stand-in backend: answers with a canned status and body and keeps the last request. */
final class Backends implements AutoCloseable {

    record Received(String method, String uri, Headers headers, String body) {}

    record Reply(int status, String contentType, String body) {}

    private final HttpServer server;
    private final AtomicReference<Received> last = new AtomicReference<>();
    private final AtomicReference<Reply> reply = new AtomicReference<>(new Reply(200, "application/json", "{}"));

    Backends() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            last.set(new Received(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    exchange.getRequestHeaders(), body));
            Reply r = reply.get();
            byte[] bytes = r.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", r.contentType());
            exchange.getResponseHeaders().set("X-Internal", "hidden");
            exchange.sendResponseHeaders(r.status(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void answer(int status, String contentType, String body) {
        reply.set(new Reply(status, contentType, body));
    }

    Received last() {
        return last.get();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
