package io.github.muszkarol.recanta.extraction.extract;

import java.util.Optional;

public interface ExtractionStore {

    Optional<Extraction> find(String tenantId, String versionId);

    void save(Extraction extraction);
}
