package io.github.muszkarol.recanta.catalog.application.port.out;

import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.VersionCleaning;
import io.github.muszkarol.recanta.catalog.domain.VersionScreening;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DocumentRepository {

    void save(Document document);

    Optional<Document> findDocument(String tenantId, String documentId);

    List<Document> findBySpace(String tenantId, String spaceId, int limit, int offset);

    void saveVersion(DocumentVersion version);

    Optional<DocumentVersion> findVersion(String tenantId, String versionId);

    List<DocumentVersion> findVersions(String tenantId, String documentId);

    List<DocumentVersion> findVersions(String tenantId, Collection<String> versionIds);

    void saveCleaning(VersionCleaning cleaning);

    Optional<VersionCleaning> findCleaning(String tenantId, String versionId);

    List<VersionCleaning> findCleanings(String tenantId, Collection<String> versionIds);

    void saveScreening(VersionScreening screening);

    List<VersionScreening> findScreenings(String tenantId, Collection<String> versionIds);
}
