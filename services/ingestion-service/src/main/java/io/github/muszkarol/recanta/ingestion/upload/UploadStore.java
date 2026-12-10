package io.github.muszkarol.recanta.ingestion.upload;

import java.util.Optional;

public interface UploadStore {

    void save(Upload upload);

    Optional<Upload> find(String tenantId, String versionId);

    Optional<Upload> latest(String tenantId, String documentId);
}
