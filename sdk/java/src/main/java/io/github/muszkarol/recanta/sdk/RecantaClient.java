package io.github.muszkarol.recanta.sdk;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.muszkarol.recanta.sdk.model.AnswerReceipt;
import io.github.muszkarol.recanta.sdk.model.AnswerReport;
import io.github.muszkarol.recanta.sdk.model.Delivery;
import io.github.muszkarol.recanta.sdk.model.Revocation;
import io.github.muszkarol.recanta.sdk.model.RevocationPage;
import io.github.muszkarol.recanta.sdk.model.SearchRequest;
import io.github.muszkarol.recanta.sdk.model.SearchResponse;
import io.github.muszkarol.recanta.sdk.model.SpaceAccess;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Client of the Recanta knowledge API behind the gateway. Thread-safe; create one per agent and reuse it.
 *
 * <pre>{@code
 * var client = RecantaClient.builder("https://recanta.example.com")
 *         .tokens(ClientCredentials.keycloak(realm, "support-bot", secret, null))
 *         .model("bielik-11b")
 *         .build();
 * }</pre>
 */
public final class RecantaClient {

    static final String MODEL_HEADER = "Recanta-Model";
    private static final String USER_AGENT = "recanta-sdk-java";
    private static final TypeReference<List<SpaceAccess>> SPACES = new TypeReference<>() {};

    private final URI baseUrl;
    private final TokenProvider tokens;
    private final HttpClient http;
    private final @Nullable String model;
    private final Duration timeout;
    private final JsonMapper json;

    private RecantaClient(Builder b) {
        this.baseUrl = b.baseUrl;
        this.tokens = Objects.requireNonNull(b.tokens, "tokens");
        this.http = b.http != null ? b.http
                : HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.model = b.model;
        this.timeout = b.timeout;
        this.json = JsonMapper.builder()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .changeDefaultPropertyInclusion(i -> i.withValueInclusion(JsonInclude.Include.NON_NULL))
                .build();
    }

    public static Builder builder(String baseUrl) {
        return new Builder(baseUrl);
    }

    /** Permission-aware hybrid search; results respect the agent's grants and classification limit. */
    public SearchResponse search(SearchRequest request) {
        return send("POST", "/api/knowledge/search", request, SearchResponse.class);
    }

    public SearchResponse search(String query) {
        return search(SearchRequest.of(query));
    }

    /** Spaces the agent may search, as granted. */
    public List<SpaceAccess> spaces() {
        return json.readValue(call("GET", "/api/knowledge/spaces", null), SPACES);
    }

    /** Reports an answer to the ledger and returns a signed receipt. Prefer {@link AnswerSession}. */
    public AnswerReceipt reportAnswer(AnswerReport report) {
        return send("POST", "/api/knowledge/answers", report, AnswerReceipt.class);
    }

    /** Records that an answer reached another place after it was reported, such as an email. */
    public void addDelivery(String answerId, Delivery delivery) {
        call("POST", "/api/knowledge/answers/" + segment(answerId) + "/deliveries", delivery);
    }

    /** Revocations for this agent after the cursor, oldest first; pass null to start from the beginning. */
    public RevocationPage revocations(@Nullable String cursor) {
        String path = "/api/knowledge/revocations" + (cursor == null ? "" : "?since=" + encode(cursor));
        return send("GET", path, null, RevocationPage.class);
    }

    /** Confirms that the agent removed the revoked knowledge; {@code removedCount} is what it deleted. */
    public Revocation acknowledge(String revocationId, int removedCount) {
        return send("POST", "/api/knowledge/revocations/" + segment(revocationId) + "/ack",
                Map.of("removedCount", removedCount), Revocation.class);
    }

    /** Starts tracking retrievals for one answer. */
    public AnswerSession session() {
        return new AnswerSession(this);
    }

    private <T> T send(String method, String path, @Nullable Object body, Class<T> type) {
        return json.readValue(call(method, path, body), type);
    }

    private String call(String method, String path, @Nullable Object body) {
        HttpResponse<String> response = execute(method, path, body);
        if (response.statusCode() == 401) {
            tokens.invalidate();
            response = execute(method, path, body);
        }
        if (response.statusCode() >= 400) {
            throw problem(response);
        }
        return response.body();
    }

    private HttpResponse<String> execute(String method, String path, @Nullable Object body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(baseUrl.resolve(path))
                .timeout(timeout)
                .header("Authorization", "Bearer " + tokens.token())
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT);
        if (model != null) {
            request.header(MODEL_HEADER, model);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        }
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new RecantaException("Recanta not reachable at " + baseUrl, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RecantaException("Interrupted while calling Recanta", e);
        }
    }

    private RecantaException problem(HttpResponse<String> response) {
        String detail = "HTTP " + response.statusCode();
        String code = null;
        try {
            JsonNode node = json.readTree(response.body());
            detail = node.path("detail").asString(node.path("title").asString(detail));
            code = node.path("code").asString(node.path("reason").asString(null));
        } catch (JacksonException e) {
            // not a problem document; keep the status line
        }
        return new RecantaException(response.statusCode(), code, detail);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** Encodes an identifier as one path segment; a dot segment would resolve to another path. */
    private static String segment(String value) {
        if (value.isEmpty() || value.equals(".") || value.equals("..")) {
            throw new IllegalArgumentException("Invalid identifier: " + value);
        }
        return encode(value).replace("+", "%20");
    }

    public static final class Builder {

        private final URI baseUrl;
        private @Nullable TokenProvider tokens;
        private @Nullable HttpClient http;
        private @Nullable String model;
        private Duration timeout = Duration.ofSeconds(30);

        private Builder(String baseUrl) {
            this.baseUrl = URI.create(baseUrl.endsWith("/") ? baseUrl : baseUrl + "/");
        }

        public Builder tokens(TokenProvider tokens) {
            this.tokens = tokens;
            return this;
        }

        /** Model the answers are generated with; a grant may allow only some models. */
        public Builder model(String model) {
            this.model = model;
            return this;
        }

        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public Builder httpClient(HttpClient http) {
            this.http = http;
            return this;
        }

        public RecantaClient build() {
            return new RecantaClient(this);
        }
    }
}
