package io.github.muszkarol.recanta.catalog.application.port.out;

import io.github.muszkarol.recanta.catalog.domain.ArtifactType;
import java.util.Optional;

/** Object store URIs of a version's artifacts, written by ingestion, extraction and privacy events. */
public interface ArtifactRepository {

    void save(String tenantId, String versionId, ArtifactType type, String uri);

    Optional<String> find(String tenantId, String versionId, ArtifactType type);
}
