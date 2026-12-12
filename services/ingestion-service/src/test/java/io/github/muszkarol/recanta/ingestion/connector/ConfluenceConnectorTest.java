package io.github.muszkarol.recanta.ingestion.connector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.Listing;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.RemoteContent;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ConfluenceConnectorTest {

    private HttpServer server;
    private final Map<String, String> responses = new ConcurrentHashMap<>();
    private final Map<String, String> authHeaders = new ConcurrentHashMap<>();
    private final ConfluenceConnector connector = new ConfluenceConnector(HttpClient.newHttpClient(),
            JsonMapper.builder().build(), Duration.ofSeconds(5));
    private Connection connection;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String key = exchange.getRequestURI().getRawPath()
                    + (exchange.getRequestURI().getRawQuery() == null ? "" : "?" + exchange.getRequestURI().getRawQuery());
            authHeaders.put(key, String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
            String body = responses.get(key);
            byte[] bytes = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(body == null ? 404 : body.startsWith("401") ? 401 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        connection = new Connection(ConnectorKind.CONFLUENCE,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()), null, null, "bot@acme.example",
                "token-1", Set.of("acme"));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void listsCurrentPagesAcrossPaginationWithVersionFingerprints() {
        responses.put("/wiki/api/v2/spaces?keys=HR", "{\"results\":[{\"id\":\"98\",\"key\":\"HR\"}]}");
        responses.put("/wiki/api/v2/spaces/98/pages?status=current&limit=250", """
                {"results":[{"id":"1","title":"Leave policy","version":{"number":3,"createdAt":"2026-11-02T10:00:00Z"}}],
                 "_links":{"next":"/wiki/api/v2/spaces/98/pages?status=current&limit=250&cursor=abc"}}
                """);
        responses.put("/wiki/api/v2/spaces/98/pages?status=current&limit=250&cursor=abc", """
                {"results":[{"id":"2","title":"Expenses","version":{"number":1}}],"_links":{}}
                """);

        Listing listing = connector.list("wiki", connection, "HR", 10);

        assertThat(listing.truncated()).isFalse();
        assertThat(listing.items()).extracting(SourceConnector.RemoteItem::externalId).containsExactly("1", "2");
        assertThat(listing.items().getFirst().fingerprint()).isEqualTo("v3");
        assertThat(listing.items().getFirst().modifiedAt()).hasToString("2026-11-02T10:00:00Z");
        String expected = "Basic " + Base64.getEncoder()
                .encodeToString("bot@acme.example:token-1".getBytes(StandardCharsets.UTF_8));
        assertThat(authHeaders.values()).containsOnly(expected);
    }

    @Test
    void stopsAtTheLimitAndReportsATruncatedListing() {
        responses.put("/wiki/api/v2/spaces?keys=HR", "{\"results\":[{\"id\":\"98\"}]}");
        responses.put("/wiki/api/v2/spaces/98/pages?status=current&limit=250", """
                {"results":[{"id":"1","title":"a","version":{"number":1}},{"id":"2","title":"b","version":{"number":1}}]}
                """);

        Listing listing = connector.list("wiki", connection, "HR", 1);

        assertThat(listing.truncated()).isTrue();
        assertThat(listing.items()).hasSize(1);
    }

    @Test
    void fetchesAPageAsAnHtmlDocumentWithAnEscapedTitle() {
        responses.put("/wiki/api/v2/pages/1?body-format=storage", """
                {"id":"1","title":"Leave <policy>","body":{"storage":{"value":"<p>26 days of leave.</p>"}}}
                """);

        RemoteContent content = connector.fetch("wiki", connection, "HR",
                new SourceConnector.RemoteItem("1", "Leave policy", "v3", 0, null));

        String html = new String(content.content(), StandardCharsets.UTF_8);
        assertThat(content.title()).isEqualTo("Leave <policy>");
        assertThat(content.filename()).endsWith(".html");
        assertThat(html).contains("<title>Leave &lt;policy&gt;</title>").contains("<p>26 days of leave.</p>");
    }

    @Test
    void usesABearerTokenWithoutAUsername() {
        responses.put("/wiki/api/v2/spaces?keys=HR", "{\"results\":[]}");
        var bearer = new Connection(ConnectorKind.CONFLUENCE, connection.url(), null, null, null, "pat-1", Set.of());

        assertThatThrownBy(() -> connector.list("wiki", bearer, "HR", 10)).isInstanceOf(ConnectorException.class)
                .hasMessageContaining("Space not found");
        assertThat(authHeaders.get("/wiki/api/v2/spaces?keys=HR")).isEqualTo("Bearer pat-1");
    }

    @Test
    void mapsRefusedCredentialsAndRejectsLinksToOtherHosts() {
        responses.put("/wiki/api/v2/spaces?keys=HR", "401");
        assertThatThrownBy(() -> connector.list("wiki", connection, "HR", 10))
                .isInstanceOfSatisfying(ConnectorException.class,
                        e -> assertThat(e.reason()).isEqualTo(ConnectorException.Reason.FORBIDDEN));

        responses.put("/wiki/api/v2/spaces?keys=HR", "{\"results\":[{\"id\":\"98\"}]}");
        responses.put("/wiki/api/v2/spaces/98/pages?status=current&limit=250",
                "{\"results\":[],\"_links\":{\"next\":\"http://attacker.example/steal\"}}");
        assertThatThrownBy(() -> connector.list("wiki", connection, "HR", 10))
                .hasMessageContaining("leaves the Confluence site");
    }

    @Test
    void validatesSpaceKeysAndPageIds() {
        for (String bad : List.of("", "HR/../x", "a b")) {
            assertThatThrownBy(() -> connector.validateScope(connection, bad)).isInstanceOf(ConnectorException.class);
        }
        connector.validateScope(connection, "~jdoe");
        assertThatThrownBy(() -> connector.fetch("wiki", connection, "HR",
                new SourceConnector.RemoteItem("1/../2", "x", "v1", 0, null)))
                .hasMessageContaining("Invalid page id");
    }
}
