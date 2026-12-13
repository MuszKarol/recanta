package io.github.muszkarol.recanta.ingestion.upload;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public class InMemoryUploadStore implements UploadStore {

    public final Map<String, Upload> uploads = new LinkedHashMap<>();

    @Override
    public void save(Upload upload) {
        uploads.put(upload.versionId(), upload);
    }

    @Override
    public Optional<Upload> find(String tenantId, String versionId) {
        return Optional.ofNullable(uploads.get(versionId)).filter(u -> u.tenantId().equals(tenantId));
    }

    @Override
    public Optional<Upload> latest(String tenantId, String documentId) {
        return uploads.values().stream()
                .filter(u -> u.tenantId().equals(tenantId) && u.documentId().equals(documentId))
                .max(Comparator.comparingInt(Upload::number));
    }
}
