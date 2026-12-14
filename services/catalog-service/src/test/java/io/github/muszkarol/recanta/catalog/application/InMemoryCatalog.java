package io.github.muszkarol.recanta.catalog.application;

import io.github.muszkarol.recanta.catalog.application.port.out.ArtifactRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.DocumentRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.ReviewTaskRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceRepository;
import io.github.muszkarol.recanta.catalog.domain.ArtifactType;
import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.catalog.domain.VersionCleaning;
import io.github.muszkarol.recanta.catalog.domain.VersionScreening;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory adapters for application tests. */
class InMemoryCatalog
        implements SpaceRepository, DocumentRepository, ReviewTaskRepository, ArtifactRepository, DomainEventPublisher {

    final Map<String, KnowledgeSpace> spaces = new LinkedHashMap<>();
    final Map<String, Document> documents = new LinkedHashMap<>();
    final Map<String, DocumentVersion> versions = new LinkedHashMap<>();
    final Map<String, VersionScreening> screenings = new LinkedHashMap<>();
    final Map<String, VersionCleaning> cleanings = new LinkedHashMap<>();
    final Map<String, ReviewTask> tasks = new LinkedHashMap<>();
    final Map<String, String> artifacts = new LinkedHashMap<>();
    final List<String> publishedTopics = new ArrayList<>();
    final List<EventEnvelope<?>> publishedEvents = new ArrayList<>();

    @Override
    public void save(KnowledgeSpace space) {
        spaces.put(space.id(), space);
    }

    @Override
    public Optional<KnowledgeSpace> findSpace(String tenantId, String spaceId) {
        return Optional.ofNullable(spaces.get(spaceId)).filter(s -> s.tenantId().equals(tenantId));
    }

    @Override
    public List<KnowledgeSpace> findAll(String tenantId, Collection<String> spaceIds) {
        return spaces.values().stream().filter(s -> s.tenantId().equals(tenantId) && spaceIds.contains(s.id()))
                .toList();
    }

    @Override
    public void save(Document document) {
        documents.put(document.id(), document);
    }

    @Override
    public Optional<Document> findDocument(String tenantId, String documentId) {
        return Optional.ofNullable(documents.get(documentId)).filter(d -> d.tenantId().equals(tenantId));
    }

    @Override
    public List<Document> findBySpace(String tenantId, String spaceId, int limit, int offset) {
        return documents.values().stream().filter(d -> d.spaceId().equals(spaceId)).skip(offset).limit(limit).toList();
    }

    @Override
    public void saveVersion(DocumentVersion version) {
        versions.put(version.id(), version);
    }

    @Override
    public Optional<DocumentVersion> findVersion(String tenantId, String versionId) {
        return Optional.ofNullable(versions.get(versionId)).filter(v -> v.tenantId().equals(tenantId));
    }

    @Override
    public List<DocumentVersion> findVersions(String tenantId, String documentId) {
        return versions.values().stream().filter(v -> v.documentId().equals(documentId))
                .sorted(Comparator.comparingInt(DocumentVersion::number)).toList();
    }

    @Override
    public List<DocumentVersion> findVersions(String tenantId, Collection<String> versionIds) {
        return versions.values().stream().filter(v -> versionIds.contains(v.id())).toList();
    }

    @Override
    public void saveCleaning(VersionCleaning cleaning) {
        cleanings.put(cleaning.versionId(), cleaning);
    }

    @Override
    public Optional<VersionCleaning> findCleaning(String tenantId, String versionId) {
        return Optional.ofNullable(cleanings.get(versionId)).filter(c -> c.tenantId().equals(tenantId));
    }

    @Override
    public List<VersionCleaning> findCleanings(String tenantId, Collection<String> versionIds) {
        return cleanings.values().stream().filter(c -> versionIds.contains(c.versionId())).toList();
    }

    @Override
    public void saveScreening(VersionScreening screening) {
        screenings.put(screening.versionId(), screening);
    }

    @Override
    public List<VersionScreening> findScreenings(String tenantId, Collection<String> versionIds) {
        return screenings.values().stream().filter(s -> versionIds.contains(s.versionId())).toList();
    }

    @Override
    public void save(ReviewTask task) {
        tasks.put(task.id(), task);
    }

    @Override
    public Optional<ReviewTask> findTask(String tenantId, String taskId) {
        return Optional.ofNullable(tasks.get(taskId));
    }

    @Override
    public List<ReviewTask> findOpen(String tenantId, Collection<String> spaceIds) {
        return tasks.values().stream()
                .filter(t -> t.status() == ReviewTask.Status.OPEN && spaceIds.contains(t.spaceId())).toList();
    }

    @Override
    public void publish(String topic, EventEnvelope<?> event) {
        publishedTopics.add(topic);
        publishedEvents.add(event);
    }

    @Override
    public void save(String tenantId, String versionId, ArtifactType type, String uri) {
        artifacts.put(versionId + "/" + type, uri);
    }

    @Override
    public Optional<String> find(String tenantId, String versionId, ArtifactType type) {
        return Optional.ofNullable(artifacts.get(versionId + "/" + type));
    }
}
