package io.github.muszkarol.recanta.ingestion.connector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.RemoteItem;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

@Tag("extended")
@Tag("security")
class ConnectorScopeSecurityTest {

    private final S3Connector s3 = new S3Connector();
    private final Connection bucket = new Connection(ConnectorKind.S3, null, "eu-central-1", "acme-docs", null, null,
            Set.of("acme"));

    @ParameterizedTest
    @ValueSource(strings = {"docs/", "docs/hr/2026/", "", "Reports (final)/", "a_b-c.d*e!f'g/"})
    void acceptsPlainKeyPrefixes(String prefix) {
        assertThatCode(() -> s3.validateScope(bucket, prefix)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/etc/", "../other/", "docs/../../", "docs/..", "..", "docs\\..\\x", "docs/%2e%2e/",
            "docs/\u0000/", "docs/\n", "docs/\r\n", "docs/\t", "docs/?versionId=1", "docs/#x", "docs/&x",
            "docs/~x", "docs/\u2025/", "docs/\uFF0E\uFF0E/", "d\u00F3cs/", "docs/\u202Egpj.exe", "docs/{x}",
            "docs/$x", "docs/@x", "docs/:x", "docs/;x", "docs/=x", "docs/[x]", "docs/<x>", "docs/\"x\"",
            "docs/|x", "docs/`x", "docs/^x", "docs/,x", "docs/+x"})
    void refusesKeyPrefixesThatEscapeOrSmuggle(String prefix) {
        assertThatThrownBy(() -> s3.validateScope(bucket, prefix)).isInstanceOfSatisfying(ConnectorException.class,
                e -> assertThat(e.reason()).isEqualTo(ConnectorException.Reason.INVALID));
    }

    @Test
    void refusesPrefixesLongerThanTheLimit() {
        assertThatCode(() -> s3.validateScope(bucket, "a".repeat(512))).doesNotThrowAnyException();
        assertThatThrownBy(() -> s3.validateScope(bucket, "a".repeat(513))).isInstanceOf(ConnectorException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void refusesConnectionsWithoutABucket(String name) {
        Connection none = new Connection(ConnectorKind.S3, null, "eu-central-1", name, null, null, Set.of("acme"));

        assertThatThrownBy(() -> s3.validateScope(none, "docs/")).isInstanceOf(ConnectorException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"other/secret.pdf", "doc/x.pdf", "Docs/x.pdf", "/docs/x.pdf", "", "secret.pdf"})
    void neverFetchesKeysOutsideTheSourcePrefix(String key) {
        RemoteItem item = new RemoteItem(key, "x.pdf", "etag", 10, null);

        assertThatThrownBy(() -> s3.fetch("docs", bucket, "docs/", item))
                .isInstanceOfSatisfying(ConnectorException.class,
                        e -> assertThat(e.reason()).isEqualTo(ConnectorException.Reason.INVALID));
    }

    private HttpServer confluence;
    private HttpServer elsewhere;
    private final Map<String, String> responses = new ConcurrentHashMap<>();
    private final List<String> leaked = new CopyOnWriteArrayList<>();
    private final ConfluenceConnector wiki = new ConfluenceConnector(HttpClient.newHttpClient(),
            JsonMapper.builder().build(), Duration.ofSeconds(5));
    private Connection site;

    @BeforeEach
    void start() throws IOException {
        confluence = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        confluence.createContext("/", exchange -> {
            URI uri = exchange.getRequestURI();
            String key = uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
            String body = responses.get(key);
            byte[] bytes = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(body == null ? 404 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        confluence.start();
        elsewhere = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        elsewhere.createContext("/", exchange -> {
            leaked.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
            exchange.sendResponseHeaders(200, 2);
            exchange.getResponseBody().write("{}".getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        elsewhere.start();
        site = new Connection(ConnectorKind.CONFLUENCE, URI.create("http://127.0.0.1:" + port(confluence)), null,
                null, "bot@acme.example", "token-1", Set.of("acme"));
    }

    @AfterEach
    void stop() {
        confluence.stop(0);
        elsewhere.stop(0);
    }

    private static int port(HttpServer server) {
        return server.getAddress().getPort();
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR", "hr", "~557058abc", "TEAM_1", "a-b", "X"})
    void acceptsSpaceKeys(String key) {
        assertThatCode(() -> wiki.validateScope(site, key)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "HR ", "HR/../x", "HR?keys=OTHER", "HR&keys=OTHER", "HR#x", "HR%26x", "~",
            "~~HR", "H R", "HR\n", "HR\u0000", "\u0124R", "HR\uFF0F", "../HR", "HR;x", "HR,OTHER", "HR+OTHER"})
    void refusesSpaceKeysThatCouldChangeTheQuery(String key) {
        assertThatThrownBy(() -> wiki.validateScope(site, key)).isInstanceOf(ConnectorException.class);
        assertThatThrownBy(() -> wiki.list("wiki", site, key, 10)).isInstanceOf(ConnectorException.class);
    }

    @Test
    void refusesSpaceKeysLongerThanTheLimit() {
        assertThatCode(() -> wiki.validateScope(site, "K".repeat(255))).doesNotThrowAnyException();
        assertThatThrownBy(() -> wiki.validateScope(site, "K".repeat(256))).isInstanceOf(ConnectorException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-1", "1.0", "1/../../admin", "1?body-format=raw", "1#x", "1 ", " 1", "\u0661",
            "1%2F..", "123456789012345678901", "0x10", "1\n", "1;2"})
    void refusesPageIdsThatAreNotPlainNumbers(String id) {
        RemoteItem item = new RemoteItem(id, "Page", "v1", 0, null);

        assertThatThrownBy(() -> wiki.fetch("wiki", site, "HR", item)).isInstanceOfSatisfying(ConnectorException.class,
                e -> assertThat(e.reason()).isEqualTo(ConnectorException.Reason.INVALID));
    }

    static Stream<String> escapingLinks() {
        return Stream.of(
                "http://127.0.0.1:%2$d/wiki/api/v2/x",
                "//127.0.0.1:%2$d/wiki/api/v2/x",
                "http://localhost:%1$d/wiki/api/v2/x",
                "https://127.0.0.1:%1$d/wiki/api/v2/x",
                "HTTP://127.0.0.1:%2$d/wiki/api/v2/x",
                "http://127.0.0.1:%1$d@127.0.0.1:%2$d/wiki/api/v2/x",
                "http://bot@127.0.0.1:%1$d/wiki/api/v2/x",
                "http://127.0.0.1:%2$d#@127.0.0.1:%1$d/wiki",
                "http://127.0.0.1:%1$d.evil.test/wiki",
                "ftp://127.0.0.1:%1$d/wiki",
                "file:///etc/passwd",
                "jar:file:///tmp/x.jar!/a",
                "mailto:bot@acme.example",
                "javascript:alert(1)",
                "http:/127.0.0.1:%2$d/wiki",
                "\\\\127.0.0.1:%2$d\\wiki",
                "/wiki/api/v2/x y",
                "/wiki/api/v2/%%zz",
                "http://[::1]:%2$d/wiki",
                "http://127.0.0.1:%1$d:%2$d/wiki",
                "http://127.1:%2$d/wiki",
                "http://0x7f.0.0.1:%2$d/wiki");
    }

    @ParameterizedTest
    @MethodSource("escapingLinks")
    void neverFollowsPaginationOffTheConfiguredSite(String template) {
        String link = template.formatted(port(confluence), port(elsewhere));
        responses.put("/wiki/api/v2/spaces?keys=HR", "{\"results\":[{\"id\":\"98\",\"key\":\"HR\"}]}");
        responses.put("/wiki/api/v2/spaces/98/pages?status=current&limit=250",
                "{\"results\":[{\"id\":\"1\",\"title\":\"A\",\"version\":{\"number\":1}}],\"_links\":{\"next\":"
                        + JsonMapper.builder().build().writeValueAsString(link) + "}}");

        assertThatThrownBy(() -> wiki.list("wiki", site, "HR", 10)).isInstanceOf(ConnectorException.class);
        assertThat(leaked).isEmpty();
    }

    @Test
    void followsRelativeAndSameSiteLinks() {
        String next = "/wiki/api/v2/spaces/98/pages?status=current&limit=250&cursor=b";
        responses.put("/wiki/api/v2/spaces?keys=HR", "{\"results\":[{\"id\":\"98\",\"key\":\"HR\"}]}");
        responses.put("/wiki/api/v2/spaces/98/pages?status=current&limit=250",
                "{\"results\":[{\"id\":\"1\",\"version\":{\"number\":1}}],\"_links\":{\"next\":\"" + next + "\"}}");
        String absolute = "http://127.0.0.1:" + port(confluence) + next + "&c=2";
        responses.put(next, "{\"results\":[{\"id\":\"2\",\"version\":{\"number\":1}}],"
                + "\"_links\":{\"next\":\"" + absolute + "\"}}");
        responses.put(next + "&c=2", "{\"results\":[{\"id\":\"3\",\"version\":{\"number\":1}}]}");

        assertThat(wiki.list("wiki", site, "HR", 10).items()).extracting(RemoteItem::externalId)
                .containsExactly("1", "2", "3");
    }

    @Test
    void escapesPageTitlesInTheGeneratedDocument() {
        responses.put("/wiki/api/v2/pages/7?body-format=storage",
                "{\"title\":\"</title><script>alert(1)</script>\",\"body\":{\"storage\":{\"value\":\"<p>x</p>\"}}}");

        String html = new String(wiki.fetch("wiki", site, "HR", new RemoteItem("7", "", "v1", 0, null)).content(),
                StandardCharsets.UTF_8);

        assertThat(html).doesNotContain("<script>").contains("&lt;/title&gt;&lt;script&gt;");
    }
}
