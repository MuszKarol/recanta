package io.github.muszkarol.recanta.ingestion.connector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.Listing;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector.RemoteItem;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class S3ConnectorIT {

    @Container
    static final MinIOContainer MINIO = new MinIOContainer(DockerImageName
            .parse("pgsty/minio:RELEASE.2026-08-04T00-00-00Z").asCompatibleSubstituteFor("minio/minio"));

    static S3Client admin;
    static Connection connection;
    static final S3Connector connector = new S3Connector();

    @BeforeAll
    static void bucket() {
        admin = S3Client.builder().endpointOverride(URI.create(MINIO.getS3URL())).forcePathStyle(true)
                .region(Region.US_EAST_1).credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(MINIO.getUserName(), MINIO.getPassword())))
                .build();
        admin.createBucket(b -> b.bucket("shared-docs"));
        put("policies/returns.txt", "Returns within 30 days.");
        put("policies/hr/leave.md", "# Leave\n26 days.");
        put("policies/hr/", "");
        put("other/secret.txt", "not in scope");
        connection = new Connection(ConnectorKind.S3, URI.create(MINIO.getS3URL()), "us-east-1", "shared-docs",
                MINIO.getUserName(), MINIO.getPassword(), Set.of("acme"));
    }

    @AfterAll
    static void close() {
        connector.close();
        admin.close();
    }

    private static void put(String key, String content) {
        admin.putObject(b -> b.bucket("shared-docs").key(key), RequestBody.fromString(content));
    }

    @Test
    void listsObjectsUnderThePrefixWithEtagsAndSkipsFolders() {
        Listing listing = connector.list("files", connection, "policies/", 100);

        assertThat(listing.truncated()).isFalse();
        assertThat(listing.items()).extracting(RemoteItem::externalId)
                .containsExactlyInAnyOrder("policies/returns.txt", "policies/hr/leave.md");
        RemoteItem returns = listing.items().stream().filter(i -> i.name().equals("returns.txt")).findFirst()
                .orElseThrow();
        assertThat(returns.fingerprint()).doesNotContain("\"").isNotBlank();
        assertThat(returns.sizeBytes()).isEqualTo(23);
    }

    @Test
    void aChangedObjectGetsANewFingerprint() {
        put("drafts/changing.txt", "v1");
        String before = fingerprint("drafts/changing.txt");

        put("drafts/changing.txt", "v2");

        assertThat(fingerprint("drafts/changing.txt")).isNotEqualTo(before);
    }

    @Test
    void truncatesAtTheLimit() {
        assertThat(connector.list("files", connection, "policies/", 1).truncated()).isTrue();
    }

    @Test
    void fetchesContentOnlyInsideThePrefix() {
        var item = new RemoteItem("policies/hr/leave.md", "leave.md", "x", 0, null);

        var content = connector.fetch("files", connection, "policies/", item);

        assertThat(content.filename()).isEqualTo("leave.md");
        assertThat(new String(content.content(), StandardCharsets.UTF_8)).startsWith("# Leave");
        assertThatThrownBy(() -> connector.fetch("files", connection, "policies/",
                new RemoteItem("other/secret.txt", "secret.txt", "x", 0, null)))
                .hasMessageContaining("outside the source prefix");
    }

    @Test
    void reportsMissingBucketsAndRefusedCredentials() {
        var missing = new Connection(ConnectorKind.S3, connection.url(), null, "nope", connection.username(),
                connection.secret(), Set.of("acme"));
        assertThatThrownBy(() -> connector.list("missing", missing, "", 10))
                .isInstanceOfSatisfying(ConnectorException.class,
                        e -> assertThat(e.reason()).isEqualTo(ConnectorException.Reason.NOT_FOUND));

        var wrong = new Connection(ConnectorKind.S3, connection.url(), null, "shared-docs", "intruder",
                "wrong-secret", Set.of("acme"));
        assertThatThrownBy(() -> connector.list("wrong", wrong, "", 10))
                .isInstanceOfSatisfying(ConnectorException.class,
                        e -> assertThat(e.reason()).isEqualTo(ConnectorException.Reason.FORBIDDEN));
    }

    private static String fingerprint(String key) {
        return connector.list("files", connection, key, 10).items().getFirst().fingerprint();
    }
}
