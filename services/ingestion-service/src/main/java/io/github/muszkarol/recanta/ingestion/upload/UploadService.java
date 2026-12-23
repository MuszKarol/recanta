package io.github.muszkarol.recanta.ingestion.upload;

import static io.github.muszkarol.recanta.commons.authz.RelationTuple.space;
import static io.github.muszkarol.recanta.commons.authz.RelationTuple.user;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.hash.HashChain;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.ingestion.IngestionProperties;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Stores the raw file, records the version and starts the pipeline with {@code document.uploaded}. */
public class UploadService {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);

    /** @param origin the connector source a file was mirrored from, null for direct uploads */
    public record UploadRequest(String filename, byte[] content, String title, List<String> tags,
            @Nullable String origin) {

        public UploadRequest(String filename, byte[] content, String title, List<String> tags) {
            this(filename, content, title, tags, null);
        }
    }

    /** Column sizes of upload.filename and upload.title. */
    private static final int MAX_FILENAME = 255;
    private static final int MAX_TITLE = 500;

    private final UploadStore uploads;
    private final ObjectStorage storage;
    private final Relations relations;
    private final ContentInspector inspector;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final IngestionProperties props;
    private final Clock clock;

    public UploadService(UploadStore uploads, ObjectStorage storage, Relations relations, ContentInspector inspector,
            DomainEventPublisher events, AuditClient audit, IngestionProperties props, Clock clock) {
        this.uploads = uploads;
        this.storage = storage;
        this.relations = relations;
        this.inspector = inspector;
        this.events = events;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public Upload newDocument(CallerContext caller, String spaceId, UploadRequest request) {
        requireEditor(caller, spaceId);
        String documentId = Ids.newId("doc", clock.instant());
        return store(caller, spaceId, documentId, 1, request);
    }

    @Transactional
    public Upload newVersion(CallerContext caller, String documentId, UploadRequest request) {
        Upload latest = uploads.latest(caller.tenantId(), documentId)
                .orElseThrow(() -> new IngestionException(IngestionException.Reason.NOT_FOUND,
                        "Document not found: " + documentId));
        requireEditor(caller, latest.spaceId());
        if (latest.sha256().equals(HashChain.sha256Hex(request.content()))) {
            throw new IngestionException(IngestionException.Reason.UNCHANGED,
                    "Content is identical to version " + latest.number());
        }
        String title = request.title().isBlank() ? latest.title() : request.title();
        return store(caller, latest.spaceId(), documentId, latest.number() + 1,
                new UploadRequest(request.filename(), request.content(), title, request.tags(), request.origin()));
    }

    private Upload store(CallerContext caller, String spaceId, String documentId, int number, UploadRequest r) {
        if (r.content().length == 0) {
            throw new IngestionException(IngestionException.Reason.EMPTY, "File is empty");
        }
        requireStorable("Filename", r.filename(), MAX_FILENAME);
        requireStorable("Title", r.title(), MAX_TITLE);
        String type = inspector.detect(r.content(), r.filename());
        if (!props.allowedTypes().contains(type)) {
            throw new IngestionException(IngestionException.Reason.UNSUPPORTED_TYPE, "Unsupported type: " + type);
        }
        Instant now = clock.instant();
        String versionId = Ids.newId("ver", now);
        String key = caller.tenantId() + "/" + documentId + "/" + versionId + "/" + safe(r.filename());
        URI raw = storage.put(props.rawBucket(), key, r.content(), type);
        discardOnRollback(raw);
        try {
            return record(caller, spaceId, documentId, number, r, versionId, type, raw, now);
        } catch (RuntimeException e) {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                discard(raw);
            }
            throw e;
        }
    }

    private Upload record(CallerContext caller, String spaceId, String documentId, int number, UploadRequest r,
            String versionId, String type, URI raw, Instant now) {
        String sha = HashChain.sha256Hex(r.content());
        Upload upload = new Upload(versionId, caller.tenantId(), spaceId, documentId, number, title(r), r.filename(),
                type, r.content().length, sha, raw, null, null, UploadStatus.STORED, null, caller.subjectId(), now);
        uploads.save(upload);

        var payload = new DocumentUploaded(caller.tenantId(), spaceId, documentId, versionId, number, raw.toString(),
                type, sha, caller.subjectId(), now, upload.title(), r.tags());
        events.publish(Topics.DOCUMENT_UPLOADED,
                EventEnvelope.of("document.uploaded", caller.tenantId(), null, payload, now));
        Map<String, String> attributes = new HashMap<>(Map.of("document", documentId, "sha256", sha, "type", type));
        if (r.origin() != null) {
            attributes.put("origin", r.origin());
        }
        audit.record(new AuditEvent(now, caller.tenantId(), caller.actorType(),
                caller.subjectId(), "document.uploaded", "version", versionId, "OK", null, attributes));
        return upload;
    }

    /** The raw object is written before the transaction commits; a rollback must not leave it behind. */
    private void discardOnRollback(URI raw) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        discard(raw);
                    }
                }
            });
        }
    }

    private void discard(URI raw) {
        try {
            storage.delete(raw);
        } catch (RuntimeException e) {
            log.warn("Could not delete the raw object {} of a failed upload", raw, e);
        }
    }

    /** Empty when the version does not exist or lies in a space the caller cannot view. */
    @Transactional(readOnly = true)
    public Optional<Upload> visible(CallerContext caller, String versionId) {
        return uploads.find(caller.tenantId(), versionId)
                .filter(u -> relations.check(user(caller.subjectId()), "viewer", space(u.spaceId())));
    }

    public Set<String> viewableSpaces(CallerContext caller) {
        return relations.listObjects(user(caller.subjectId()), "viewer", "space");
    }

    private void requireEditor(CallerContext caller, String spaceId) {
        if (!relations.check(user(caller.subjectId()), "editor", space(spaceId))) {
            throw new IngestionException(IngestionException.Reason.FORBIDDEN, "Editor role required on " + spaceId);
        }
    }

    private static String title(UploadRequest r) {
        if (!r.title().isBlank()) {
            return r.title();
        }
        int dot = r.filename().lastIndexOf('.');
        return dot > 0 ? r.filename().substring(0, dot) : r.filename();
    }

    private static void requireStorable(String field, String value, int maxLength) {
        if (value.length() > maxLength) {
            throw new IngestionException(IngestionException.Reason.INVALID,
                    field + " is longer than " + maxLength + " characters");
        }
        if (value.chars().anyMatch(Character::isISOControl)) {
            throw new IngestionException(IngestionException.Reason.INVALID, field + " contains control characters");
        }
    }

    static String safe(@Nullable String filename) {
        if (filename == null || filename.isBlank()) {
            return "upload.bin";
        }
        String base = filename.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        return cleaned.isBlank() || cleaned.startsWith(".") ? "upload.bin" : cleaned;
    }
}
