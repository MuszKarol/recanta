package io.github.muszkarol.recanta.compliance.adapter.archive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ObjectLockRetentionMode;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class S3ArchiveIT {

    static final String BUCKET = "recanta-breach-reports";

    @Container
    static final MinIOContainer MINIO = new MinIOContainer(DockerImageName
            .parse("pgsty/minio:RELEASE.2026-08-04T00-00-00Z").asCompatibleSubstituteFor("minio/minio"));

    static S3Client s3;
    static S3Archive archive;

    @BeforeAll
    static void lockedBucket() {
        s3 = S3Client.builder().endpointOverride(URI.create(MINIO.getS3URL())).forcePathStyle(true)
                .region(Region.US_EAST_1).credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(MINIO.getUserName(), MINIO.getPassword())))
                .build();
        s3.createBucket(b -> b.bucket(BUCKET).objectLockEnabledForBucket(true));
        s3.putObjectLockConfiguration(b -> b.bucket(BUCKET).objectLockConfiguration(c -> c
                .objectLockEnabled("Enabled")
                .rule(r -> r.defaultRetention(d -> d.mode(ObjectLockRetentionMode.GOVERNANCE).days(1)))));
        archive = new S3Archive(s3, BUCKET);
    }

    @Test
    void readsThePinnedVersionEvenBehindADeleteMarker() {
        String uri = archive.put("acme/rcl_1/brp_1/v1/bex_1.pdf", bytes("%PDF report"), "application/pdf");

        assertThat(uri).startsWith("s3://" + BUCKET + "/acme/rcl_1/brp_1/v1/bex_1.pdf?versionId=");
        s3.deleteObject(b -> b.bucket(BUCKET).key("acme/rcl_1/brp_1/v1/bex_1.pdf"));

        assertThat(new String(archive.get(uri).orElseThrow(), StandardCharsets.UTF_8)).isEqualTo("%PDF report");
    }

    @Test
    void theLockedVersionCannotBeRemoved() {
        String uri = archive.put("acme/rcl_1/brp_1/v1/bex_2.zip", bytes("evidence"), "application/zip");
        String versionId = uri.substring(uri.indexOf("versionId=") + "versionId=".length());

        assertThatThrownBy(() -> s3.deleteObject(b -> b.bucket(BUCKET).key("acme/rcl_1/brp_1/v1/bex_2.zip")
                .versionId(versionId))).isInstanceOf(S3Exception.class);
        assertThat(archive.get(uri)).hasValue(bytes("evidence"));
    }

    @Test
    void aMissingObjectIsEmptyRatherThanAnError() {
        assertThat(archive.get("s3://" + BUCKET + "/acme/rcl_1/brp_9/v1/never-written.pdf")).isEmpty();
    }

    @Test
    void refusesObjectsOutsideTheArchive() {
        assertThatThrownBy(() -> archive.get("s3://other-bucket/key"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
