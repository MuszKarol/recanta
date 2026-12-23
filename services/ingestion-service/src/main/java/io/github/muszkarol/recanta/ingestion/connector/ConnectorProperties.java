package io.github.muszkarol.recanta.ingestion.connector;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Source systems are configured by operators, never by users: a source only names a connection and a scope inside
 * it, so users cannot point the service at arbitrary hosts or supply credentials.
 *
 * @param connections   connection name to its endpoint and credentials
 * @param maxItemsPerRun items listed per run; a longer listing is synced in part and removals are not detected
 * @param maxItemBytes  larger remote files are skipped
 * @param minInterval   shortest allowed sync interval of a source
 * @param lease         how long a replica owns a running sync before another may take it over
 */
@ConfigurationProperties("recanta.connectors")
public record ConnectorProperties(
        @Nullable Map<String, Connection> connections,
        @Nullable Integer maxItemsPerRun,
        @Nullable Long maxItemBytes,
        @Nullable Duration minInterval,
        @Nullable Duration lease) {

    /**
     * @param url      S3 endpoint or Confluence base URL
     * @param bucket   S3 bucket the connection is limited to
     * @param username S3 access key or Confluence account email; without it Confluence uses a bearer token
     * @param secret   S3 secret key or Confluence API token
     * @param tenants  tenants allowed to use the connection; empty allows none
     */
    public record Connection(
            ConnectorKind kind,
            URI url,
            @Nullable String region,
            @Nullable String bucket,
            @Nullable String username,
            @Nullable String secret,
            @Nullable Set<String> tenants) {

        public Connection {
            tenants = tenants == null ? Set.of() : Set.copyOf(tenants);
        }

        public boolean allows(String tenantId) {
            return tenants != null && tenants.contains(tenantId);
        }
    }

    public ConnectorProperties {
        connections = connections == null ? Map.of() : Map.copyOf(connections);
        maxItemsPerRun = maxItemsPerRun == null ? 500 : maxItemsPerRun;
        maxItemBytes = maxItemBytes == null ? 50L * 1024 * 1024 : maxItemBytes;
        minInterval = minInterval == null ? Duration.ofMinutes(15) : minInterval;
        lease = lease == null ? Duration.ofMinutes(30) : lease;
    }
}
