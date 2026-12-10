package io.github.muszkarol.recanta.commons.storage;

import java.net.URI;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

public class S3ObjectStorage implements ObjectStorage {

    private final S3Client s3;

    public S3ObjectStorage(S3Client s3) {
        this.s3 = s3;
    }

    @Override
    public URI put(String bucket, String key, byte[] content, String contentType) {
        s3.putObject(b -> b.bucket(bucket).key(key).contentType(contentType), RequestBody.fromBytes(content));
        return ObjectStorage.uri(bucket, key);
    }

    @Override
    public byte[] get(URI uri) {
        return s3.getObjectAsBytes(b -> b.bucket(ObjectStorage.bucket(uri)).key(ObjectStorage.key(uri))).asByteArray();
    }

    @Override
    public void delete(URI uri) {
        s3.deleteObject(b -> b.bucket(ObjectStorage.bucket(uri)).key(ObjectStorage.key(uri)));
    }
}
