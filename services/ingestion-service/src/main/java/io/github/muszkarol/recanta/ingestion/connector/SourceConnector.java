package io.github.muszkarol.recanta.ingestion.connector;

import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Reads documents from one kind of source system. Implementations throw {@link ConnectorException}. */
public interface SourceConnector {

    /**
     * @param fingerprint changes whenever the remote content changes (ETag, page version)
     */
    record RemoteItem(String externalId, String name, String fingerprint, long sizeBytes,
            @Nullable Instant modifiedAt) {}

    /** @param truncated more items exist than were listed */
    record Listing(List<RemoteItem> items, boolean truncated) {}

    record RemoteContent(String filename, String title, byte[] content) {}

    ConnectorKind kind();

    /** Checks that a scope is well formed before a source is saved; does not call the remote system. */
    void validateScope(Connection connection, String scope);

    Listing list(String connectionName, Connection connection, String scope, int limit);

    RemoteContent fetch(String connectionName, Connection connection, String scope, RemoteItem item);
}
