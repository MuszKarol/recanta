package io.github.muszkarol.recanta.sdk;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** OAuth 2 client credentials grant with an in-memory token cache. */
public final class ClientCredentials implements TokenProvider {

    private static final Duration EARLY_REFRESH = Duration.ofSeconds(30);

    private final URI tokenEndpoint;
    private final String clientId;
    private final String clientSecret;
    private final @Nullable String scope;
    private final HttpClient http;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    private @Nullable String token;
    private Instant expiresAt = Instant.MIN;

    public ClientCredentials(URI tokenEndpoint, String clientId, String clientSecret, @Nullable String scope) {
        this(tokenEndpoint, clientId, clientSecret, scope, HttpClient.newHttpClient(), Clock.systemUTC());
    }

    ClientCredentials(URI tokenEndpoint, String clientId, String clientSecret, @Nullable String scope,
            HttpClient http, Clock clock) {
        this.tokenEndpoint = tokenEndpoint;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.scope = scope;
        this.http = http;
        this.clock = clock;
    }

    /** Token endpoint of a Keycloak realm, such as {@code https://id.example.com/realms/recanta}. */
    public static ClientCredentials keycloak(String realmUrl, String clientId, String clientSecret,
            @Nullable String scope) {
        String base = realmUrl.endsWith("/") ? realmUrl.substring(0, realmUrl.length() - 1) : realmUrl;
        return new ClientCredentials(URI.create(base + "/protocol/openid-connect/token"), clientId, clientSecret,
                scope);
    }

    @Override
    public synchronized String token() {
        Instant now = clock.instant();
        if (token == null || !now.isBefore(expiresAt)) {
            fetch(now);
        }
        return token;
    }

    @Override
    public synchronized void invalidate() {
        token = null;
    }

    private void fetch(Instant now) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "client_credentials");
        form.put("client_id", clientId);
        form.put("client_secret", clientSecret);
        if (scope != null && !scope.isBlank()) {
            form.put("scope", scope);
        }
        String body = form.entrySet().stream()
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest request = HttpRequest.newBuilder(tokenEndpoint)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new RecantaException("Token endpoint not reachable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RecantaException("Interrupted while fetching a token", e);
        }
        if (response.statusCode() != 200) {
            throw new RecantaException(response.statusCode(), null, "Token request failed");
        }
        JsonNode node = json.readTree(response.body());
        String accessToken = node.path("access_token").asString(null);
        if (accessToken == null) {
            throw new RecantaException(response.statusCode(), null, "Token response has no access_token");
        }
        long lifetime = node.path("expires_in").asLong(60);
        token = accessToken;
        expiresAt = now.plusSeconds(lifetime).minus(EARLY_REFRESH);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
