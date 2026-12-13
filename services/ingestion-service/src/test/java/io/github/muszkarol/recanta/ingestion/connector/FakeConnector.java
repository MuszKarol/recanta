package io.github.muszkarol.recanta.ingestion.connector;

import io.github.muszkarol.recanta.ingestion.connector.ConnectorException.Reason;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A remote folder held in memory: put, change and remove files between runs. */
class FakeConnector implements SourceConnector {

    record File(String content, int version, long size) {}

    final Map<String, File> files = new LinkedHashMap<>();
    final Set<String> broken = new HashSet<>();
    final List<String> fetched = new ArrayList<>();
    boolean listingFails;

    void put(String name, String content) {
        File old = files.get(name);
        files.put(name, new File(content, old == null ? 1 : old.version() + 1, content.length()));
    }

    void putSized(String name, String content, long size) {
        files.put(name, new File(content, 1, size));
    }

    @Override
    public ConnectorKind kind() {
        return ConnectorKind.S3;
    }

    @Override
    public void validateScope(Connection connection, String scope) {
        if (scope.contains("..")) {
            throw new ConnectorException(Reason.INVALID, "bad scope");
        }
    }

    @Override
    public Listing list(String connectionName, Connection connection, String scope, int limit) {
        if (listingFails) {
            throw new ConnectorException(Reason.REMOTE, "bucket unreachable");
        }
        List<RemoteItem> items = files.entrySet().stream()
                .map(e -> new RemoteItem(e.getKey(), e.getKey(), "v" + e.getValue().version(), e.getValue().size(),
                        null))
                .toList();
        return items.size() > limit ? new Listing(items.subList(0, limit), true) : new Listing(items, false);
    }

    @Override
    public RemoteContent fetch(String connectionName, Connection connection, String scope, RemoteItem item) {
        if (broken.contains(item.externalId())) {
            throw new ConnectorException(Reason.REMOTE, "read timed out");
        }
        fetched.add(item.externalId());
        return new RemoteContent(item.externalId(), "",
                files.get(item.externalId()).content().getBytes(StandardCharsets.UTF_8));
    }
}
