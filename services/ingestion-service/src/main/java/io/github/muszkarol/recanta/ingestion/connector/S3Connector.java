package io.github.muszkarol.recanta.ingestion.connector;

import io.github.muszkarol.recanta.ingestion.connector.ConnectorException.Reason;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;

/** Mirrors objects under a key prefix of the bucket the connection is limited to. The scope is the prefix. */
public class S3Connector implements SourceConnector, AutoCloseable {

    private static final Pattern PREFIX = Pattern.compile("[A-Za-z0-9!_.*'() /-]{0,512}");

    private final Map<String, S3Client> clients = new ConcurrentHashMap<>();

    @Override
    public ConnectorKind kind() {
        return ConnectorKind.S3;
    }

    @Override
    public void validateScope(Connection connection, String scope) {
        if (connection.bucket() == null || connection.bucket().isBlank()) {
            throw new ConnectorException(Reason.INVALID, "The connection has no bucket");
        }
        if (!PREFIX.matcher(scope).matches() || scope.startsWith("/") || scope.contains("..")) {
            throw new ConnectorException(Reason.INVALID, "Invalid key prefix: " + scope);
        }
    }

    @Override
    public Listing list(String connectionName, Connection connection, String scope, int limit) {
        validateScope(connection, scope);
        List<RemoteItem> items = new ArrayList<>();
        try {
            var pages = client(connectionName, connection)
                    .listObjectsV2Paginator(b -> b.bucket(connection.bucket()).prefix(scope));
            for (S3Object object : pages.contents()) {
                if (object.key().endsWith("/")) {
                    continue;
                }
                if (items.size() == limit) {
                    return new Listing(items, true);
                }
                items.add(new RemoteItem(object.key(), name(object.key()), object.eTag().replace("\"", ""),
                        object.size(), object.lastModified()));
            }
            return new Listing(items, false);
        } catch (NoSuchBucketException e) {
            throw new ConnectorException(Reason.NOT_FOUND, "Bucket not found: " + connection.bucket(), e);
        } catch (SdkException e) {
            throw remote(e);
        }
    }

    @Override
    public RemoteContent fetch(String connectionName, Connection connection, String scope, RemoteItem item) {
        if (!item.externalId().startsWith(scope)) {
            throw new ConnectorException(Reason.INVALID, "Key outside the source prefix: " + item.externalId());
        }
        try {
            byte[] content = client(connectionName, connection)
                    .getObjectAsBytes(b -> b.bucket(connection.bucket()).key(item.externalId())).asByteArray();
            return new RemoteContent(name(item.externalId()), "", content);
        } catch (NoSuchKeyException e) {
            throw new ConnectorException(Reason.NOT_FOUND, "Object not found: " + item.externalId(), e);
        } catch (SdkException e) {
            throw remote(e);
        }
    }

    private static ConnectorException remote(SdkException e) {
        if (e instanceof S3Exception s3 && (s3.statusCode() == 401 || s3.statusCode() == 403)) {
            return new ConnectorException(Reason.FORBIDDEN, "Access denied by the bucket", e);
        }
        return new ConnectorException(Reason.REMOTE, "S3 request failed: " + e.getMessage(), e);
    }

    private S3Client client(String name, Connection c) {
        return clients.computeIfAbsent(name, _ -> {
            var builder = S3Client.builder().endpointOverride(c.url()).forcePathStyle(true)
                    .region(Region.of(c.region() == null ? "us-east-1" : c.region()));
            if (c.username() != null && c.secret() != null) {
                builder.credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(c.username(), c.secret())));
            } else {
                builder.credentialsProvider(DefaultCredentialsProvider.builder().build());
            }
            return builder.build();
        });
    }

    private static String name(String key) {
        return key.substring(key.lastIndexOf('/') + 1);
    }

    @Override
    public void close() {
        clients.values().forEach(S3Client::close);
        clients.clear();
    }
}
