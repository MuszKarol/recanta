package io.github.muszkarol.recanta.compliance.adapter.archive;

import io.github.muszkarol.recanta.compliance.application.CompliancePorts;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Exports go to a bucket with object lock and a default retention, so a stored version cannot be overwritten or
 * removed. A delete still adds a delete marker that hides the object, so the URI pins the version written and
 * reads always ask for it: {@code s3://bucket/key?versionId=...}.
 */
public class S3Archive implements CompliancePorts.Archive {

    private static final String VERSION = "versionId=";

    private final S3Client s3;
    private final String bucket;

    public S3Archive(S3Client s3, String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    public String put(String key, byte[] content, String contentType) {
        String versionId = s3.putObject(b -> b.bucket(bucket).key(key).contentType(contentType),
                RequestBody.fromBytes(content)).versionId();
        String uri = "s3://" + bucket + "/" + key;
        return versionId == null ? uri : uri + "?" + VERSION + URLEncoder.encode(versionId, StandardCharsets.UTF_8);
    }

    @Override
    public Optional<byte[]> get(String uri) {
        URI location = URI.create(uri);
        if (!"s3".equals(location.getScheme()) || !bucket.equals(location.getHost())) {
            throw new IllegalArgumentException("Not in the archive bucket: " + uri);
        }
        String key = location.getPath().substring(1);
        String versionId = versionId(location.getRawQuery());
        try {
            return Optional.of(s3.getObjectAsBytes(b -> b.bucket(bucket).key(key).versionId(versionId))
                    .asByteArray());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    private static @Nullable String versionId(@Nullable String query) {
        if (query == null || !query.startsWith(VERSION)) {
            return null;
        }
        return URLDecoder.decode(query.substring(VERSION.length()), StandardCharsets.UTF_8);
    }
}
