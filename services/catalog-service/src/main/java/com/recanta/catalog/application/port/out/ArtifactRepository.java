package com.recanta.catalog.application.port.out;

import com.recanta.catalog.domain.ArtifactType;
import java.util.Optional;

/** Object store URIs of a version's artifacts, written by ingestion, extraction and privacy events. */
public interface ArtifactRepository {

    void save(String tenantId, String versionId, ArtifactType type, String uri);

    Optional<String> find(String tenantId, String versionId, ArtifactType type);
}
