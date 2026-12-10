package io.github.muszkarol.recanta.commons.storage;

import java.net.URI;

/** Artifact store (MinIO through the S3 API). Objects are addressed as {@code s3://bucket/key}. */
public interface ObjectStorage {

    URI put(String bucket, String key, byte[] content, String contentType);

    byte[] get(URI uri);

    void delete(URI uri);

    static URI uri(String bucket, String key) {
        return URI.create("s3://" + bucket + "/" + key);
    }

    static String bucket(URI uri) {
        requireS3(uri);
        return uri.getHost();
    }

    static String key(URI uri) {
        requireS3(uri);
        return uri.getPath().substring(1);
    }

    private static void requireS3(URI uri) {
        if (!"s3".equals(uri.getScheme()) || uri.getHost() == null || uri.getPath().length() < 2) {
            throw new IllegalArgumentException("Not an s3://bucket/key URI: " + uri);
        }
    }
}
