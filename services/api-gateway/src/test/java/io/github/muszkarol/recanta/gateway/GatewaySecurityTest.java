package io.github.muszkarol.recanta.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Tag("extended")
@Tag("security")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.test/realms/recanta",
        "recanta.gateway.issuer=http://issuer.test/realms/recanta",
        "recanta.gateway.resource-url=http://edge.test/mcp",
        "recanta.gateway.allowed-origins=http://console.test"})
class GatewaySecurityTest {

    private static final String TOKEN = "agent-token";

    static final StubService UPSTREAM = new StubService("upstream");

    @DynamicPropertySource
    static void downstream(DynamicPropertyRegistry registry) {
        for (String name : List.of("RETRIEVAL_URL", "GRANTS_URL", "ACCESS_DECISION_URL", "AUDIT_URL", "REVIEWS_URL",
                "STEWARD_URL", "TRACE_URL", "LEDGER_URL", "TRACE_QUERY_URL", "KNOWLEDGE_API_URL", "INGESTION_URL",
                "CATALOG_URL", "MCP_SERVER_URL", "RECALL_URL", "AGENT_REGISTRY_URL", "REVOCATION_FEED_URL",
                "NOTIFICATION_URL", "COMPLIANCE_URL", "PRIVACY_URL")) {
            registry.add(name, UPSTREAM::url);
        }
    }

    @AfterAll
    static void stopStub() {
        UPSTREAM.close();
    }

    @LocalServerPort
    int port;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    RateLimiter limiter;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() {
        UPSTREAM.reset();
        Jwt jwt = Jwt.withTokenValue(TOKEN).header("alg", "RS256").subject("anna").claim("azp", "support-bot")
                .claim("tenant_id", "acme").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        given(jwtDecoder.decode(any())).willAnswer(call -> {
            if (TOKEN.equals(call.getArgument(0))) {
                return jwt;
            }
            throw new BadJwtException("bad");
        });
        given(limiter.tryAcquire(any(), any())).willReturn(RateLimiter.Decision.allow(10));
    }

    @ParameterizedTest
    @CsvSource({"POST,/mcp", "GET,/mcp/sse", "GET,/api/knowledge/receipts/keys", "GET,/api/trace/verify",
            "GET,/api/trace/stats", "GET,/api/recalls", "POST,/api/recalls", "GET,/api/recalls/rcl_1",
            "PUT,/api/agents/bot", "GET,/api/agents", "POST,/api/agents/bot/webhook/secret",
            "GET,/api/notifications", "POST,/api/notification-templates", "GET,/api/breach-reports",
            "GET,/api/steward/change-reviews", "POST,/api/grants", "DELETE,/api/grants/grt_1",
            "GET,/api/audit/events", "GET,/api/reviews", "GET,/api/access/explain", "POST,/api/knowledge/search",
            "POST,/api/knowledge/answers", "POST,/api/spaces/spc_1/documents", "GET,/api/uploads/ver_1/pipeline",
            "GET,/api/connectors", "GET,/api/pipeline/runs", "GET,/api/pseudonyms/tok_1",
            "GET,/api/spaces", "GET,/api/documents/doc_1", "GET,/api/versions/ver_1",
            "PATCH,/api/spaces/spc_1", "HEAD,/api/recalls"})
    void forwardsNothingWithoutAToken(String method, String path) throws Exception {
        assertThat(send(method, path, Map.of()).statusCode()).isEqualTo(401);
        assertThat(UPSTREAM.last()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"forged", "Bearer", "Bearer ", "Basic YWRtaW46YWRtaW4=", "bearer forged",
            "Bearer forged.token.value", "Bearer " + TOKEN + " extra", "Token " + TOKEN, "Bearer  " + TOKEN})
    void forwardsNothingWithAnUnusableToken(String authorization) throws Exception {
        assertThat(send("POST", "/api/knowledge/search", Map.of("Authorization", authorization)).statusCode())
                .isIn(400, 401);
        assertThat(UPSTREAM.last()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Recanta-Channel", "recanta-channel", "RECANTA-CHANNEL", "ReCaNtA-cHaNnEl",
            "Recanta-Tool", "recanta-tool", "RECANTA-TOOL"})
    void stripsInternalHeadersInAnyCase(String header) throws Exception {
        HttpResponse<String> response = send("POST", "/api/knowledge/search",
                Map.of("Authorization", "Bearer " + TOKEN, "Content-Type", "application/json", header, "MCP"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(UPSTREAM.last().headers().keySet())
                .noneMatch(h -> h.equalsIgnoreCase("Recanta-Channel") || h.equalsIgnoreCase("Recanta-Tool"));
    }

    @Test
    void stripsRepeatedInternalHeaders() throws Exception {
        String raw = "POST /api/knowledge/search HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer " + TOKEN
                + "\r\nContent-Type: application/json\r\nRecanta-Channel: MCP\r\nrecanta-channel: REST\r\n"
                + "RECANTA-TOOL: a\r\nRecanta-Tool: b\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}";

        assertThat(rawStatus(raw)).isEqualTo(200);
        assertThat(UPSTREAM.last().headers().keySet())
                .noneMatch(h -> h.equalsIgnoreCase("Recanta-Channel") || h.equalsIgnoreCase("Recanta-Tool"));
    }

    @Test
    void keepsOrdinaryHeaders() throws Exception {
        send("POST", "/api/knowledge/search", Map.of("Authorization", "Bearer " + TOKEN,
                "Content-Type", "application/json", "Recanta-Channel-Hint", "kept", "X-Request-Id", "req-1"));

        assertThat(UPSTREAM.last().headers().getFirst("Recanta-Channel-Hint")).isEqualTo("kept");
        assertThat(UPSTREAM.last().headers().getFirst("X-Request-Id")).isEqualTo("req-1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/notifications/ntf_1/read/../../../api/recalls",
            "/api/notifications/ntf_1/read/..%2F..%2Frecalls",
            "/api/notifications/ntf_1/read%2F..%2F..%2Frecalls",
            "/api/notifications/ntf_1%2F..%2F..%2Frecalls/read",
            "/api/notifications/..%2F..%2Fapi%2Frecalls/read",
            "/api/notifications/%2e%2e/read",
            "/api/notifications/ntf_1/read;/../../recalls",
            "/api/notifications/ntf_1;x=y/read",
            "/api/notifications//read",
            "/api/notifications/ntf_1/read/",
            "/api/notifications/ntf_1/read/extra",
            "/api/notifications/ntf_1/read%00",
            "/api/notifications/ntf_1/read%0d%0aX-Injected:%20yes",
            "/api/notifications/ntf_1/./read/../../../api/recalls",
            "//api/recalls",
            "/api//recalls",
            "/API/recalls",
            "/api/recalls%2F",
            "/api/notifications/ntf_1/read\\..\\..\\recalls"})
    void publicReadLinksOpenNothingElse(String path) throws Exception {
        int status = rawStatus("GET " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n");

        assertThat(status).as(path).isNotEqualTo(200);
        assertThat(UPSTREAM.last()).as(path).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE", "PATCH"})
    void readLinksOnlyAnswerGet(String method) throws Exception {
        assertThat(send(method, "/api/notifications/ntf_1/read?token=abc", Map.of()).statusCode()).isNotEqualTo(200);
        assertThat(UPSTREAM.last()).isNull();
    }

    @Test
    void readLinksReachUpstreamOnlyWithTheirOwnPath() throws Exception {
        assertThat(send("GET", "/api/notifications/ntf_1/read?token=abc", Map.of()).statusCode()).isEqualTo(200);
        assertThat(UPSTREAM.last().path()).isEqualTo("/api/notifications/ntf_1/read");
        assertThat(UPSTREAM.last().headers().containsKey("Authorization")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"TRACE", "CONNECT", "PROPFIND", "FOO"})
    void refusesUnusualMethods(String method) throws Exception {
        int status = rawStatus(method + " /api/recalls HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer "
                + TOKEN + "\r\nConnection: close\r\n\r\n");

        assertThat(status).isIn(400, 401, 403, 405, 501);
        assertThat(UPSTREAM.last()).isNull();
    }

    @Test
    void routesNoUnknownPath() throws Exception {
        for (String path : List.of("/api/unknown", "/internal/admin", "/actuator/env", "/actuator/heapdump",
                "/actuator/prometheus/../env", "/api")) {
            int status = send("GET", path, Map.of("Authorization", "Bearer " + TOKEN)).statusCode();
            assertThat(status).as(path).isNotEqualTo(200);
        }
        assertThat(UPSTREAM.last()).isNull();
    }

    @Test
    void sendsNoCorsGrantToForeignOrigins() throws Exception {
        for (String origin : List.of("http://evil.test", "http://console.test.evil.test", "null",
                "https://console.test", "http://console.test:4200", "http://sub.console.test")) {
            HttpResponse<String> response = send("GET", "/api/recalls",
                    Map.of("Authorization", "Bearer " + TOKEN, "Origin", origin));
            assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).as(origin).isEmpty();
        }
    }

    @Test
    void addsHardeningHeaders() throws Exception {
        HttpResponse<String> response = send("GET", "/api/recalls", Map.of());

        assertThat(response.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(v -> assertThat(v).contains("no-store"));
        assertThat(response.body()).doesNotContain("Exception").doesNotContain("at io.github");
    }

    @Test
    void doesNotPassClientForwardingClaimsUpstream() throws Exception {
        send("POST", "/api/knowledge/search", Map.of("Authorization", "Bearer " + TOKEN,
                "Content-Type", "application/json", "X-Forwarded-For", "10.0.0.66", "X-Forwarded-Host", "evil.test"));

        List<String> forwardedFor = Objects.requireNonNullElse(UPSTREAM.last().headers().get("X-Forwarded-For"),
                List.of());
        List<String> forwardedHost = Objects.requireNonNullElse(UPSTREAM.last().headers().get("X-Forwarded-Host"),
                List.of());
        assertThat(String.join(",", forwardedFor)).doesNotContain("10.0.0.66");
        assertThat(String.join(",", forwardedHost)).doesNotContain("evil.test");
    }

    @Test
    void refusesBodiesAboveTheLimitBeforeForwardingThem() throws Exception {
        int status = rawStatus("POST /api/knowledge/search HTTP/1.1\r\nHost: localhost\r\n"
                + "Authorization: Bearer " + TOKEN + "\r\nContent-Type: application/json\r\n"
                + "Content-Length: " + (60L * 1024 * 1024) + "\r\n\r\n{");

        assertThat(status).isEqualTo(413);
        assertThat(UPSTREAM.last()).isNull();
    }

    private HttpResponse<String> send(String method, String path, Map<String, String> headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, List.of("GET", "HEAD", "OPTIONS", "DELETE").contains(method)
                        ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString("{}"));
        headers.forEach(request::header);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private int rawStatus(String request) throws Exception {
        try (Socket socket = new Socket("localhost", port)) {
            socket.setSoTimeout(10_000);
            OutputStream out = socket.getOutputStream();
            out.write(request.getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            InputStream in = socket.getInputStream();
            String statusLine = new String(in.readNBytes(12), StandardCharsets.ISO_8859_1);
            return Integer.parseInt(statusLine.substring(9, 12));
        }
    }
}
