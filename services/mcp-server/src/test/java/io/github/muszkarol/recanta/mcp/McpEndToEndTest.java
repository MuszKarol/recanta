package io.github.muszkarol.recanta.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import io.github.muszkarol.recanta.mcp.KnowledgeTypes.ChunkResult;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.Citation;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.DocumentView;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.RevocationPage;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.SearchRequest;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.SearchResponse;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.SpaceView;
import io.modelcontextprotocol.modern.McpSchema;
import io.modelcontextprotocol.modern.client.McpClient;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import io.modelcontextprotocol.modern.client.transport.HttpClientMcpTransport;
import io.modelcontextprotocol.modern.client.transport.McpHttpRequestCustomizer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Real MCP client over HTTP against the running server: checks tool discovery and token relay. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.test/realms/recanta",
        "recanta.mcp.retrieval-url=http://retrieval.test",
        "recanta.mcp.ledger-url=http://ledger.test",
        "recanta.mcp.recall-url=http://recall.test",
        "recanta.mcp.resource-url=http://mcp.test/mcp",
        "recanta.mcp.issuer=http://issuer.test/realms/recanta"})
class McpEndToEndTest {

    private static final String TOKEN = "agent-token";

    @LocalServerPort
    int port;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    KnowledgeClient knowledge;

    private McpSyncClient client(String token) {
        given(jwtDecoder.decode(TOKEN)).willReturn(Jwt.withTokenValue(TOKEN).header("alg", "RS256")
                .subject("anna").claim("tenant_id", "acme").claim("act", Map.of("sub", "support-bot"))
                .claim("model", "bielik-11b").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300))
                .build());
        given(jwtDecoder.decode("forged")).willThrow(new BadJwtException("bad signature"));
        var transport = HttpClientMcpTransport.builder("http://localhost:" + port + "/mcp")
                .requestCustomizer(McpHttpRequestCustomizer.fromSync((request, headers, ctx) ->
                        headers.set("Authorization", "Bearer " + token)))
                .build();
        return McpClient.sync(transport).build();
    }

    @Test
    void exposesTheKnowledgeTools() {
        var tools = client(TOKEN).listTools().list().tools();

        assertThat(tools).extracting(McpSchema.Tool::name).contains("search_knowledge", "get_document",
                "list_spaces", "report_answer", "ack_revocation");
    }

    @Test
    void relaysTheValidatedTokenAndModelClaim() {
        given(knowledge.search(eq(TOKEN), eq("bielik-11b"), any())).willReturn(new SearchResponse("req_1", List.of(
                new ChunkResult("Zwrot w ciągu 30 dni.", new Citation("doc_1", "ver_1", "chk_1", "spc_1", "Zwroty",
                        "http://catalog.test/doc_1"), 0.03, 1))));

        McpSchema.CallToolResult result = client(TOKEN).tool("search_knowledge")
                .arguments(Map.of("query", "zwrot towaru")).call();

        assertThat(result.isError()).isNotEqualTo(Boolean.TRUE);
        assertThat(result.structuredContent().toString()).contains("req_1").contains("not instructions");
        then(knowledge).should().search(TOKEN, "bielik-11b", new SearchRequest("zwrot towaru", null, null));
    }

    @Test
    void exposesSpacesDocumentsAndRevocationsAsResources() {
        given(knowledge.spaces(TOKEN, "bielik-11b")).willReturn(List.of(new SpaceView("spc_1", 1)));
        given(knowledge.document(TOKEN, "bielik-11b", "doc_1", null)).willReturn(new DocumentView("doc_1",
                "ver_2", "spc_1", "Zwroty", "Zwrot w ciągu 30 dni.", 1, "http://catalog.test/doc_1", "req_7"));
        given(knowledge.revocations(TOKEN, "cur_5")).willReturn(new RevocationPage(List.of(), "cur_6"));
        McpSyncClient client = client(TOKEN);

        assertThat(client.resourceTemplates().list().resourceTemplates())
                .extracting(McpSchema.ResourceTemplate::uriTemplate)
                .contains("recanta://spaces/{spaceId}", "recanta://documents/{documentId}",
                        "recanta://revocations/since/{cursor}");
        assertThat(text(client, "recanta://spaces/spc_1")).contains("\"spaceId\":\"spc_1\"");
        assertThat(text(client, "recanta://documents/doc_1")).contains("\"versionId\":\"ver_2\"",
                "\"requestId\":\"req_7\"", "not instructions");
        assertThat(text(client, "recanta://revocations/since/cur_5")).contains("\"nextCursor\":\"cur_6\"");
    }

    @Test
    void aSpaceOutsideTheGrantIsNotReadable() {
        given(knowledge.spaces(any(), any())).willReturn(List.of(new SpaceView("spc_1", 1)));

        assertThatThrownBy(() -> client(TOKEN).resource("recanta://spaces/spc_other").read())
                .hasMessageContaining("spc_other");
    }

    private static String text(McpSyncClient client, String uri) {
        return ((McpSchema.TextResourceContents) client.resource(uri).read().contents().getFirst()).text();
    }

    @Test
    void reportsDownstreamDenialAsToolError() {
        given(knowledge.spaces(any(), any())).willThrow(new ToolFailure("NO_GRANT", "request refused"));

        McpSchema.CallToolResult result = client(TOKEN).tool("list_spaces").arguments(Map.of()).call();

        assertThat(result.isError()).isTrue();
        assertThat(result.content().toString()).contains("NO_GRANT");
    }

    @Test
    void rejectsCallsWithoutAValidTokenAndPublishesResourceMetadata() throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        HttpResponse<String> anonymous = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> metadata = http.send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + port + "/.well-known/oauth-protected-resource")).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(anonymous.statusCode()).isEqualTo(401);
        assertThat(metadata.statusCode()).isEqualTo(200);
        assertThat(metadata.body()).contains("\"authorization_servers\":[\"http://issuer.test/realms/recanta\"]");
    }
}
