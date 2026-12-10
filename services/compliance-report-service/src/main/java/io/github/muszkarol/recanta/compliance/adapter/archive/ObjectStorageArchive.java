package io.github.muszkarol.recanta.compliance.adapter.archive;

import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.compliance.application.CompliancePorts;
import java.net.URI;

/**
 * Exports go to a bucket created with object lock and a default retention, so the archive is WORM without this
 * service holding any delete permission. Keys contain the export id and are never reused.
 */
public class ObjectStorageArchive implements CompliancePorts.Archive {

    private final ObjectStorage storage;
    private final String bucket;

    public ObjectStorageArchive(ObjectStorage storage, String bucket) {
        this.storage = storage;
        this.bucket = bucket;
    }

    @Override
    public String put(String key, byte[] content, String contentType) {
        return storage.put(bucket, key, content, contentType).toString();
    }

    @Override
    public byte[] get(String uri) {
        URI location = URI.create(uri);
        if (!bucket.equals(ObjectStorage.bucket(location))) {
            throw new IllegalArgumentException("Not in the archive bucket: " + uri);
        }
        return storage.get(location);
    }
}
