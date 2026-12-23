package io.github.muszkarol.recanta.ingestion.connector;

import io.github.muszkarol.recanta.ingestion.connector.ConnectorException.Reason;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Mirrors the current pages of a Confluence Cloud space through REST API v2. The scope is the space key; each page
 * becomes an HTML document whose fingerprint is the page version number.
 */
public class ConfluenceConnector implements SourceConnector {

    private static final Pattern SPACE_KEY = Pattern.compile("~?[A-Za-z0-9_-]{1,255}");
    private static final Pattern PAGE_ID = Pattern.compile("\\d{1,20}");
    private static final int PAGE_SIZE = 250;

    private final HttpClient http;
    private final JsonMapper json;
    private final Duration timeout;

    public ConfluenceConnector(HttpClient http, JsonMapper json, Duration timeout) {
        this.http = http;
        this.json = json;
        this.timeout = timeout;
    }

    @Override
    public ConnectorKind kind() {
        return ConnectorKind.CONFLUENCE;
    }

    @Override
    public void validateScope(Connection connection, String scope) {
        if (!SPACE_KEY.matcher(scope).matches()) {
            throw new ConnectorException(Reason.INVALID, "Invalid space key: " + scope);
        }
    }

    @Override
    public Listing list(String connectionName, Connection connection, String scope, int limit) {
        validateScope(connection, scope);
        JsonNode spaces = get(connection, api(connection, "/spaces?keys=" + encode(scope)));
        JsonNode space = spaces.path("results").path(0);
        if (space.isMissingNode()) {
            throw new ConnectorException(Reason.NOT_FOUND, "Space not found: " + scope);
        }
        String spaceId = space.path("id").asString();
        List<RemoteItem> items = new ArrayList<>();
        URI next = api(connection, "/spaces/" + encode(spaceId) + "/pages?status=current&limit=" + PAGE_SIZE);
        while (next != null) {
            JsonNode page = get(connection, next);
            for (JsonNode result : page.path("results")) {
                if (items.size() == limit) {
                    return new Listing(items, true);
                }
                JsonNode version = result.path("version");
                items.add(new RemoteItem(result.path("id").asString(), result.path("title").asString(),
                        "v" + version.path("number").asInt(), 0, instant(version.path("createdAt").asString(null))));
            }
            next = nextLink(connection, page.path("_links").path("next").asString(null));
        }
        return new Listing(items, false);
    }

    @Override
    public RemoteContent fetch(String connectionName, Connection connection, String scope, RemoteItem item) {
        if (!PAGE_ID.matcher(item.externalId()).matches()) {
            throw new ConnectorException(Reason.INVALID, "Invalid page id: " + item.externalId());
        }
        JsonNode page = get(connection, api(connection, "/pages/" + item.externalId() + "?body-format=storage"));
        String title = page.path("title").asString(item.name());
        String body = page.path("body").path("storage").path("value").asString("");
        String escaped = HtmlUtils.htmlEscape(title);
        String html = "<!DOCTYPE html>\n<html><head><meta charset=\"utf-8\"><title>" + escaped + "</title></head>"
                + "<body><h1>" + escaped + "</h1>\n" + body + "\n</body></html>\n";
        return new RemoteContent(title + ".html", title, html.getBytes(StandardCharsets.UTF_8));
    }

    private JsonNode get(Connection connection, URI uri) {
        var request = HttpRequest.newBuilder(uri).timeout(timeout).header("Accept", "application/json").GET();
        String auth = authorization(connection);
        if (auth != null) {
            request.header("Authorization", auth);
        }
        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ConnectorException(Reason.REMOTE, "Confluence is unreachable: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ConnectorException(Reason.REMOTE, "Interrupted", e);
        }
        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new ConnectorException(Reason.FORBIDDEN, "Confluence refused the credentials (" + status + ")");
        }
        if (status == 404) {
            throw new ConnectorException(Reason.NOT_FOUND, "Not found in Confluence: " + uri.getPath());
        }
        if (status >= 300) {
            throw new ConnectorException(Reason.REMOTE, "Confluence answered " + status);
        }
        try {
            return json.readTree(response.body());
        } catch (JacksonException e) {
            throw new ConnectorException(Reason.REMOTE, "Confluence sent invalid JSON", e);
        }
    }

    private static @Nullable String authorization(Connection c) {
        if (c.secret() == null) {
            return null;
        }
        if (c.username() == null) {
            return "Bearer " + c.secret();
        }
        String pair = c.username() + ":" + c.secret();
        return "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8));
    }

    private static URI api(Connection c, String path) {
        String base = c.url().toString().replaceAll("/+$", "");
        return URI.create(base + "/wiki/api/v2" + path);
    }

    /** Follows a pagination link only on the configured host, so a response cannot redirect the credentials. */
    private static @Nullable URI nextLink(Connection c, @Nullable String link) {
        if (link == null || link.isBlank()) {
            return null;
        }
        URI next;
        try {
            next = c.url().resolve(link);
        } catch (IllegalArgumentException e) {
            throw new ConnectorException(Reason.REMOTE, "Confluence sent a malformed pagination link", e);
        }
        if (!Objects.equals(next.getScheme(), c.url().getScheme())
                || !Objects.equals(next.getAuthority(), c.url().getAuthority())) {
            throw new ConnectorException(Reason.REMOTE, "Pagination link leaves the Confluence site");
        }
        return next;
    }

    private static @Nullable Instant instant(@Nullable String value) {
        try {
            return value == null ? null : Instant.parse(value);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
