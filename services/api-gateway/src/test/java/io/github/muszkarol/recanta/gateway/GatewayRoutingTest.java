package io.github.muszkarol.recanta.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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
        "recanta.gateway.allowed-origins=http://console.test",
        "management.tracing.sampling.probability=1.0"})
class GatewayRoutingTest {

    private static final String TOKEN = "agent-token";
    private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

    static final StubService RETRIEVAL = new StubService("retrieval");
    static final StubService TRACE = new StubService("trace");
    static final StubService LEDGER = new StubService("ledger");
    static final StubService TRACE_QUERY = new StubService("trace-query");
    static final StubService KNOWLEDGE = new StubService("knowledge-api");
    static final StubService INGESTION = new StubService("ingestion");
    static final StubService CATALOG = new StubService("catalog");
    static final StubService MCP = new StubService("mcp");
    static final StubService RECALL = new StubService("recall");
    static final StubService AGENTS = new StubService("agents");
    static final StubService WEBHOOKS = new StubService("webhooks");
    static final StubService NOTIFICATIONS = new StubService("notifications");
    static final StubService COMPLIANCE = new StubService("compliance");
    static final StubService GRANTS = new StubService("grants");
    static final StubService ACCESS = new StubService("access");
    static final StubService AUDIT = new StubService("audit");
    static final StubService REVIEWS = new StubService("reviews");
    static final StubService STEWARD = new StubService("steward");
    static final List<StubService> STUBS = List.of(RETRIEVAL, TRACE, INGESTION, CATALOG, MCP, RECALL, AGENTS,
            WEBHOOKS, NOTIFICATIONS, COMPLIANCE, GRANTS, ACCESS, AUDIT, REVIEWS,
            LEDGER, TRACE_QUERY, KNOWLEDGE, STEWARD);

    @DynamicPropertySource
    static void downstream(DynamicPropertyRegistry registry) {
        registry.add("RETRIEVAL_URL", RETRIEVAL::url);
        registry.add("GRANTS_URL", GRANTS::url);
        registry.add("ACCESS_DECISION_URL", ACCESS::url);
        registry.add("AUDIT_URL", AUDIT::url);
        registry.add("REVIEWS_URL", REVIEWS::url);
        registry.add("STEWARD_URL", STEWARD::url);
        registry.add("TRACE_URL", TRACE::url);
        registry.add("LEDGER_URL", LEDGER::url);
        registry.add("TRACE_QUERY_URL", TRACE_QUERY::url);
        registry.add("KNOWLEDGE_API_URL", KNOWLEDGE::url);
        registry.add("INGESTION_URL", INGESTION::url);
        registry.add("CATALOG_URL", CATALOG::url);
        registry.add("MCP_SERVER_URL", MCP::url);
        registry.add("RECALL_URL", RECALL::url);
        registry.add("AGENT_REGISTRY_URL", AGENTS::url);
        registry.add("REVOCATION_FEED_URL", WEBHOOKS::url);
        registry.add("NOTIFICATION_URL", NOTIFICATIONS::url);
        registry.add("COMPLIANCE_URL", COMPLIANCE::url);
    }

    @AfterAll
    static void stopStubs() {
        STUBS.forEach(StubService::close);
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
        STUBS.forEach(StubService::reset);
        given(jwtDecoder.decode(TOKEN)).willReturn(Jwt.withTokenValue(TOKEN).header("alg", "RS256")
                .subject("anna").claim("azp", "support-bot").claim("tenant_id", "acme")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build());
        given(limiter.tryAcquire(any(), any())).willReturn(RateLimiter.Decision.allow(39));
    }

    private HttpResponse<String> send(String method, String path, Map<String, String> headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, method.equals("GET") || method.equals("OPTIONS") ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString("{}"));
        headers.forEach(request::header);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> authorized(String method, String path) throws Exception {
        return send(method, path, Map.of("Authorization", "Bearer " + TOKEN, "Content-Type", "application/json"));
    }

    @Test
    void relaysAgentSearchWithTokenAndTraceContext() throws Exception {
        HttpResponse<String> response = send("POST", "/api/knowledge/search", Map.of(
                "Authorization", "Bearer " + TOKEN, "Content-Type", "application/json",
                "traceparent", "00-" + TRACE_ID + "-00f067aa0ba902b7-01",
                "Recanta-Channel", "MCP", "Recanta-Tool", "search_knowledge"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue(ClientRateLimitFilter.REMAINING_HEADER)).contains("39");
        StubService.Received received = KNOWLEDGE.last();
        assertThat(received.path()).isEqualTo("/api/knowledge/search");
        assertThat(received.headers().getFirst("Authorization")).isEqualTo("Bearer " + TOKEN);
        assertThat(received.headers().getFirst("traceparent")).contains(TRACE_ID);
        assertThat(received.headers().containsKey("Recanta-Channel")).isFalse();
        assertThat(received.headers().containsKey("Recanta-Tool")).isFalse();
        then(limiter).should().tryAcquire(eq("support-bot"), eq(new RateLimitProperties.Limit(20, 40)));
    }

    @Test
    void routesEachApiToItsService() throws Exception {
        assertThat(authorized("POST", "/api/knowledge/answers").body()).contains("knowledge-api");
        assertThat(authorized("POST", "/api/knowledge/answers/ans_1/deliveries").body()).contains("knowledge-api");
        assertThat(authorized("GET", "/api/knowledge/receipts/keys").body()).contains("ledger");
        assertThat(authorized("GET", "/api/trace/verify").body()).contains("\"trace\"");
        assertThat(authorized("GET", "/api/trace/stats").body()).contains("trace-query");
        assertThat(authorized("GET", "/api/trace/agents/support-bot/usage").body()).contains("trace-query");
        assertThat(authorized("GET", "/api/knowledge/spaces").body()).contains("knowledge-api");
        assertThat(authorized("POST", "/api/grants").body()).contains("grants");
        assertThat(authorized("POST", "/api/grants/grt_1/renew").body()).contains("grants");
        assertThat(authorized("GET", "/api/access/explain?agentId=a&documentId=d").body()).contains("access");
        assertThat(authorized("GET", "/api/audit/events?action=grant.").body()).contains("audit");
        assertThat(authorized("POST", "/api/spaces/spc_1/documents").body()).contains("ingestion");
        assertThat(authorized("POST", "/api/documents/doc_1/versions").body()).contains("ingestion");
        assertThat(authorized("GET", "/api/spaces/spc_1/documents").body()).contains("catalog");
        assertThat(authorized("GET", "/api/documents/doc_1").body()).contains("catalog");
        assertThat(authorized("GET", "/api/reviews").body()).contains("reviews");
        assertThat(authorized("POST", "/api/reviews/rev_1/approve").body()).contains("reviews");
        assertThat(authorized("POST", "/mcp").body()).contains("mcp");
        assertThat(authorized("POST", "/api/recalls").body()).contains("recall");
        assertThat(authorized("GET", "/api/knowledge/revocations").body()).contains("knowledge-api");
        assertThat(authorized("POST", "/api/knowledge/revocations/rev_1/ack").body()).contains("knowledge-api");
    }

    @Test
    void rejectsRequestsWithoutTokenAndPointsToResourceMetadata() throws Exception {
        HttpResponse<String> response = send("POST", "/api/knowledge/search", Map.of());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate")).hasValueSatisfying(value ->
                assertThat(value).contains("resource_metadata=").contains("/.well-known/oauth-protected-resource"));
        assertThat(KNOWLEDGE.last()).isNull();
    }

    @Test
    void publishesResourceMetadataForMcpClients() throws Exception {
        HttpResponse<String> root = send("GET", "/.well-known/oauth-protected-resource", Map.of());
        HttpResponse<String> mcp = send("GET", "/.well-known/oauth-protected-resource/mcp", Map.of());

        assertThat(root.statusCode()).isEqualTo(200);
        assertThat(root.body()).contains("\"resource\":\"http://edge.test/mcp\"")
                .contains("\"authorization_servers\":[\"http://issuer.test/realms/recanta\"]");
        assertThat(mcp.statusCode()).isEqualTo(200);
        assertThat(mcp.body()).contains("\"resource\":\"http://edge.test/mcp\"");
        assertThat(MCP.last()).isNull();
    }

    @Test
    void throttlesClientsOverTheirLimit() throws Exception {
        given(limiter.tryAcquire(any(), any())).willReturn(new RateLimiter.Decision(false, 0, 3));

        HttpResponse<String> response = authorized("POST", "/api/knowledge/search");

        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(response.headers().firstValue("Retry-After")).contains("3");
        assertThat(response.body()).contains("RATE_LIMITED");
        assertThat(KNOWLEDGE.last()).isNull();
    }

    @Test
    void routesAgentRegistration() throws Exception {
        HttpResponse<String> response = authorized("PUT", "/api/agents/support-bot");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(AGENTS.last().path()).isEqualTo("/api/agents/support-bot");
        assertThat(RECALL.last()).isNull();
    }

    @Test
    void routesAgentWebhooksToTheFeed() throws Exception {
        assertThat(authorized("POST", "/api/agents/support-bot/webhook/secret").statusCode()).isEqualTo(200);
        assertThat(authorized("GET", "/api/agents/support-bot/webhook/deliveries").body()).contains("webhooks");
        assertThat(WEBHOOKS.last().path()).isEqualTo("/api/agents/support-bot/webhook/deliveries");
        assertThat(AGENTS.last()).isNull();
    }

    @Test
    void routesTemplatesAndDeliveriesToTheNotificationService() throws Exception {
        assertThat(authorized("POST", "/api/notification-templates/tpl_1/approve").body()).contains("notifications");
        assertThat(NOTIFICATIONS.last().path()).isEqualTo("/api/notification-templates/tpl_1/approve");
        assertThat(authorized("GET", "/api/notifications?recallId=rcl_1").statusCode()).isEqualTo(200);
        assertThat(NOTIFICATIONS.last().path()).isEqualTo("/api/notifications");
        assertThat(send("GET", "/api/notification-templates", Map.of()).statusCode()).isEqualTo(401);
        assertThat(RECALL.last()).isNull();
    }

    @Test
    void routesBreachReportsToTheComplianceService() throws Exception {
        assertThat(authorized("GET", "/api/breach-reports?recallId=rcl_1").body()).contains("compliance");
        assertThat(COMPLIANCE.last().path()).isEqualTo("/api/breach-reports");
        assertThat(authorized("GET", "/api/breach-reports/brp_1/exports/bex_1").statusCode()).isEqualTo(200);
        assertThat(COMPLIANCE.last().path()).isEqualTo("/api/breach-reports/brp_1/exports/bex_1");
        assertThat(send("GET", "/api/breach-reports", Map.of()).statusCode()).isEqualTo(401);
        assertThat(RECALL.last()).isNull();
    }

    @Test
    void routesChangeReviewsToTheStewardAgent() throws Exception {
        assertThat(authorized("GET", "/api/steward/change-reviews/stats").body()).contains("steward");
        assertThat(STEWARD.last().path()).isEqualTo("/api/steward/change-reviews/stats");
        assertThat(send("GET", "/api/steward/change-reviews", Map.of()).statusCode()).isEqualTo(401);
    }

    @Test
    void routesConnectorSourcesToIngestionAndLeavesSpacesToTheCatalog() throws Exception {
        assertThat(authorized("GET", "/api/connectors/src_1/runs").body()).contains("ingestion");
        assertThat(INGESTION.last().path()).isEqualTo("/api/connectors/src_1/runs");
        assertThat(authorized("POST", "/api/spaces/spc_1/connectors").body()).contains("ingestion");
        assertThat(authorized("GET", "/api/spaces/spc_1").body()).contains("catalog");
        assertThat(send("GET", "/api/connectors", Map.of()).statusCode()).isEqualTo(401);
    }

    @Test
    void routesPipelineRunsToIngestion() throws Exception {
        assertThat(authorized("GET", "/api/pipeline/runs?state=STALLED").body()).contains("ingestion");
        assertThat(INGESTION.last().path()).isEqualTo("/api/pipeline/runs");
        assertThat(authorized("GET", "/api/uploads/ver_1/pipeline").body()).contains("ingestion");
        assertThat(INGESTION.last().path()).isEqualTo("/api/uploads/ver_1/pipeline");
    }

    @Test
    void notificationReadLinksNeedNoToken() throws Exception {
        HttpResponse<String> response = send("GET", "/api/notifications/ntf_1/read?token=abc", Map.of());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(RECALL.last().path()).isEqualTo("/api/notifications/ntf_1/read");
        assertThat(send("GET", "/api/recalls", Map.of()).statusCode()).isEqualTo(401);
    }

    @Test
    void answersConsolePreflightWithoutToken() throws Exception {
        HttpResponse<String> response = send("OPTIONS", "/api/recalls", Map.of(
                "Origin", "http://console.test", "Access-Control-Request-Method", "POST",
                "Access-Control-Request-Headers", "authorization,content-type"));
        HttpResponse<String> foreign = send("OPTIONS", "/api/recalls", Map.of(
                "Origin", "http://evil.test", "Access-Control-Request-Method", "POST"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).contains("http://console.test");
        assertThat(foreign.statusCode()).isEqualTo(403);
        assertThat(RECALL.last()).isNull();
    }

    @Test
    void healthProbesStayPublic() throws Exception {
        assertThat(send("GET", "/actuator/health/liveness", Map.of()).statusCode()).isEqualTo(200);
    }
}
