package io.github.muszkarol.recanta.knowledge;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

/**
 * Forwards one call with the caller's own token, so every service behind re-validates identity and scopes and
 * nothing here can widen them. Status, body and the headers a client needs come back unchanged.
 */
public class Relay {

    public static final String CHANNEL = "REST";
    public static final String MODEL_HEADER = "Recanta-Model";

    private static final Logger log = LoggerFactory.getLogger(Relay.class);
    private static final List<String> RETURNED_HEADERS = List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.LOCATION,
            HttpHeaders.RETRY_AFTER);

    private final Map<Backend, RestClient> clients;

    public Relay(Map<Backend, RestClient> clients) {
        this.clients = Map.copyOf(clients);
    }

    /** {@code path} is a URI template; {@code variables} fill it and are encoded once. */
    public ResponseEntity<byte[]> forward(Backend backend, HttpMethod method, String tool, String token,
            @Nullable String model, Map<String, @Nullable String> query, byte @Nullable [] body, String path,
            Object... variables) {
        RestClient client = clients.get(backend);
        try {
            RestClient.RequestBodySpec request = client.method(method)
                    .uri(u -> withQuery(u.path(path), query).build(variables))
                    .headers(h -> {
                        h.setBearerAuth(token);
                        h.set("Recanta-Channel", CHANNEL);
                        h.set("Recanta-Tool", tool);
                        if (model != null) {
                            h.set(MODEL_HEADER, model);
                        }
                    });
            if (body != null) {
                request.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            return request.exchange((req, res) -> {
                HttpHeaders headers = new HttpHeaders();
                for (String name : RETURNED_HEADERS) {
                    List<String> values = res.getHeaders().get(name);
                    if (values != null) {
                        headers.put(name, values);
                    }
                }
                byte[] payload = res.getBody().readAllBytes();
                return ResponseEntity.status(res.getStatusCode()).headers(headers).body(payload);
            });
        } catch (ResourceAccessException e) {
            log.warn("{} unreachable for {}: {}", backend, tool, e.getMessage());
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                    "A service needed to answer is unavailable; the request was not served");
            problem.setProperty("reason", "UPSTREAM_UNAVAILABLE");
            throw new UpstreamUnavailable(problem, e);
        }
    }

    private static UriBuilder withQuery(UriBuilder uri, Map<String, @Nullable String> query) {
        query.forEach((name, value) -> {
            if (value != null) {
                uri.queryParam(name, value);
            }
        });
        return uri;
    }

    public static class UpstreamUnavailable extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final transient ProblemDetail problem;

        UpstreamUnavailable(ProblemDetail problem, Throwable cause) {
            super(problem.getDetail(), cause);
            this.problem = problem;
        }

        public ProblemDetail problem() {
            return problem;
        }
    }
}
