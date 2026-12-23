package io.github.muszkarol.recanta.catalog.domain;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Central unit of the catalog: chunks, vectors and lineage all hang off a version. */
public record DocumentVersion(
        String id,
        String tenantId,
        String documentId,
        int number,
        String sha256,
        VersionStatus status,
        Classification classification,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        @Nullable String recallId,
        @Nullable String replacementVersionId) {

    public DocumentVersion moveTo(VersionStatus target, Instant at) {
        if (!status.canMoveTo(target)) {
            throw CatalogException.conflict("Version " + id + " cannot move from " + status + " to " + target);
        }
        return new DocumentVersion(id, tenantId, documentId, number, sha256, target, classification, createdBy,
                createdAt, at, recallId, replacementVersionId);
    }

    public DocumentVersion reclassify(Classification value, Instant at) {
        return new DocumentVersion(id, tenantId, documentId, number, sha256, status, value, createdBy, createdAt, at,
                recallId, replacementVersionId);
    }

    /** RECALLED keeps the version in the catalog as evidence, linked to the recall and its replacement. */
    public DocumentVersion recall(String recall, @Nullable String replacement, Instant at) {
        if (status == VersionStatus.RECALLED) {
            return this;
        }
        DocumentVersion moved = moveTo(VersionStatus.RECALLED, at);
        return new DocumentVersion(id, tenantId, documentId, number, sha256, moved.status, classification, createdBy,
                createdAt, at, recall, replacement);
    }
}
