package io.github.muszkarol.recanta.catalog.application;

import io.github.muszkarol.recanta.catalog.application.port.in.CreateSpaceCommand;
import io.github.muszkarol.recanta.catalog.application.port.in.DocumentDetails;
import io.github.muszkarol.recanta.catalog.application.port.out.DocumentRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceAccess;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceRepository;
import io.github.muszkarol.recanta.catalog.domain.CatalogException;
import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewPolicy;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.SpaceStatusChanged;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Spaces, documents and version publication. Pipeline events move versions through their lifecycle. */
@Transactional
public class CatalogService {

    public static final Set<String> ROLES = Set.of("owner", "steward", "editor", "viewer", "auditor");

    private final SpaceRepository spaces;
    private final DocumentRepository documents;
    private final SpaceAccess access;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final Clock clock;

    public CatalogService(SpaceRepository spaces, DocumentRepository documents, SpaceAccess access, DomainEventPublisher events, AuditClient audit, Clock clock) {
        this.spaces = spaces;
        this.documents = documents;
        this.access = access;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public KnowledgeSpace createSpace(CallerContext caller, CreateSpaceCommand cmd) {
        Instant now = clock.instant();
        var space = new KnowledgeSpace(Ids.newId("spc", now), caller.tenantId(), cmd.name(), caller.subjectId(),
                cmd.defaultClassification(),
                Objects.requireNonNullElse(cmd.anonymizationProfile(), "pseudonymize"),
                Objects.requireNonNullElse(cmd.chunkingStrategy(), "recursive-800"),
                Objects.requireNonNullElse(cmd.embeddingModel(), "bge-m3"),
                cmd.retentionDays(), new ReviewPolicy(cmd.reviewRequired(), cmd.autoApproveMax()), false, now);
        spaces.save(space);
        access.grant(caller.subjectId(), "owner", space.id());
        record(caller, "space.created", "space", space.id(), "OK", Map.of("name", space.name()));
        return space;
    }

    @Transactional(readOnly = true)
    public List<KnowledgeSpace> visibleSpaces(CallerContext caller) {
        return spaces.findAll(caller.tenantId(), access.spacesWith(caller.subjectId(), "viewer"));
    }

    @Transactional(readOnly = true)
    public KnowledgeSpace space(CallerContext caller, String spaceId) {
        requireRole(caller, "viewer", spaceId);
        return requireSpace(caller.tenantId(), spaceId);
    }

    public void assignRole(CallerContext caller, String spaceId, String userId, String role) {
        if (!ROLES.contains(role)) {
            throw new CatalogException(CatalogException.Code.INVALID_ROLE, "Unknown role: " + role);
        }
        requireRole(caller, "owner", spaceId);
        requireSpace(caller.tenantId(), spaceId);
        access.grant(userId, role, spaceId);
        record(caller, "space.role_assigned", "space", spaceId, "OK", Map.of("user", userId, "role", role));
    }

    public void removeRole(CallerContext caller, String spaceId, String userId, String role) {
        requireRole(caller, "owner", spaceId);
        access.revoke(userId, role, spaceId);
        record(caller, "space.role_removed", "space", spaceId, "OK", Map.of("user", userId, "role", role));
    }

    /** Kill switch: a frozen space returns nothing to agents until unfrozen. */
    public KnowledgeSpace setFrozen(CallerContext caller, String spaceId, boolean frozen, String reason) {
        requireRole(caller, "steward", spaceId);
        KnowledgeSpace updated = requireSpace(caller.tenantId(), spaceId).withFrozen(frozen);
        spaces.save(updated);
        Instant now = clock.instant();
        var payload = new SpaceStatusChanged(caller.tenantId(), spaceId, frozen, reason, caller.subjectId(), now);
        events.publish(Topics.SPACE_STATUS_CHANGED,
                EventEnvelope.of("space.status_changed", caller.tenantId(), null, payload, now));
        record(caller, frozen ? "space.frozen" : "space.unfrozen", "space", spaceId, "OK", Map.of("reason", reason));
        return updated;
    }

    @Transactional(readOnly = true)
    public List<Document> documents(CallerContext caller, String spaceId, int limit, int offset) {
        requireRole(caller, "viewer", spaceId);
        return documents.findBySpace(caller.tenantId(), spaceId, limit, offset);
    }

    @Transactional(readOnly = true)
    public DocumentDetails document(CallerContext caller, String documentId) {
        Document doc = documents.findDocument(caller.tenantId(), documentId)
                .orElseThrow(() -> CatalogException.notFound("Document", documentId));
        requireRole(caller, "viewer", doc.spaceId());
        List<DocumentVersion> versions = documents.findVersions(caller.tenantId(), documentId);
        List<String> ids = versions.stream().map(DocumentVersion::id).toList();
        return new DocumentDetails(doc, versions, documents.findScreenings(caller.tenantId(), ids),
                documents.findCleanings(caller.tenantId(), ids));
    }

    public DocumentVersion withdraw(CallerContext caller, String versionId, String reason) {
        DocumentVersion version = requireVersion(caller.tenantId(), versionId);
        Document doc = requireDocument(caller.tenantId(), version.documentId());
        requireRole(caller, "owner", doc.spaceId());
        DocumentVersion withdrawn = version.moveTo(VersionStatus.WITHDRAWN, clock.instant());
        documents.saveVersion(withdrawn);
        if (versionId.equals(doc.activeVersionId())) {
            documents.save(doc.withActiveVersion(null));
        }
        record(caller, "version.withdrawn", "version", versionId, "OK", Map.of("reason", reason));
        return withdrawn;
    }

    /** Called when indexing finished: switches the active version and archives the previous one. */
    public void publishIndexed(String tenantId, String versionId) {
        Instant now = clock.instant();
        DocumentVersion version = requireVersion(tenantId, versionId);
        if (version.status() == VersionStatus.PUBLISHED) {
            return;
        }
        Document doc = requireDocument(tenantId, version.documentId());
        DocumentVersion published = version.moveTo(VersionStatus.INDEXED, now).moveTo(VersionStatus.PUBLISHED, now);
        documents.saveVersion(published);
        @Nullable String previous = doc.activeVersionId();
        if (previous != null && !previous.equals(versionId)) {
            documents.findVersion(tenantId, previous)
                    .filter(v -> v.status() == VersionStatus.PUBLISHED)
                    .ifPresent(v -> documents.saveVersion(v.moveTo(VersionStatus.ARCHIVED, now)));
        }
        documents.save(doc.withActiveVersion(versionId));
        var payload = new VersionPublished(tenantId, doc.spaceId(), doc.id(), versionId, previous,
                published.classification().level(), now);
        events.publish(Topics.VERSION_PUBLISHED, EventEnvelope.of("version.published", tenantId, null, payload, now));
    }

    KnowledgeSpace requireSpace(String tenantId, String spaceId) {
        return spaces.findSpace(tenantId, spaceId).orElseThrow(() -> CatalogException.notFound("Space", spaceId));
    }

    Document requireDocument(String tenantId, String documentId) {
        return documents.findDocument(tenantId, documentId)
                .orElseThrow(() -> CatalogException.notFound("Document", documentId));
    }

    DocumentVersion requireVersion(String tenantId, String versionId) {
        return documents.findVersion(tenantId, versionId)
                .orElseThrow(() -> CatalogException.notFound("Version", versionId));
    }

    void requireRole(CallerContext caller, String role, String spaceId) {
        if (!access.has(caller.subjectId(), role, spaceId)) {
            throw CatalogException.forbidden("Role " + role + " required on space " + spaceId);
        }
    }

    void record(CallerContext caller, String action, String type, String id, String decision,
            Map<String, String> attrs) {
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.isDelegated() ? "AGENT" : "USER",
                caller.subjectId(), action, type, id, decision, null, attrs));
    }
}
