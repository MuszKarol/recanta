package io.github.muszkarol.recanta.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.test/realms/recanta",
        "recanta.gateway.issuer=http://issuer.test/realms/recanta",
        "recanta.gateway.resource-url=http://edge.test/mcp",
        "recanta.gateway.allowed-origins=http://console.test"})
class GatewayUpstreamDownTest {

    private static final String TOKEN = "steward-token";

    @DynamicPropertySource
    static void downstream(DynamicPropertyRegistry registry) {
        registry.add("TRACE_QUERY_URL", () -> "http://localhost:" + closedPort());
    }

    private static int closedPort() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @LocalServerPort
    int port;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    RateLimiter limiter;

    @Test
    void answersServiceUnavailableWhenTheServiceIsDown() throws Exception {
        given(jwtDecoder.decode(TOKEN)).willReturn(Jwt.withTokenValue(TOKEN).header("alg", "RS256")
                .subject("anna").claim("azp", "console").claim("tenant_id", "acme")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build());
        given(limiter.tryAcquire(any(), any())).willReturn(RateLimiter.Decision.allow(39));

        var response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/trace/stats"))
                        .header("Authorization", "Bearer " + TOKEN).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.headers().firstValue("Retry-After")).contains("5");
        assertThat(response.headers().firstValue("Content-Type")).contains("application/problem+json");
        assertThat(response.body()).contains("not reachable");
    }
}
