package io.github.muszkarol.recanta.catalog.domain;

import java.util.EnumSet;
import java.util.Set;

/** Lifecycle of a document version; see "Data model and document lifecycle" in the architecture document. */
public enum VersionStatus {
    UPLOADED,
    EXTRACTED,
    CLEANED,
    PII_PROCESSED,
    IN_REVIEW,
    APPROVED,
    REJECTED,
    INDEXED,
    PUBLISHED,
    ARCHIVED,
    WITHDRAWN,
    RECALLED,
    PURGED;

    public Set<VersionStatus> next() {
        return switch (this) {
            case UPLOADED -> EnumSet.of(EXTRACTED, WITHDRAWN);
            case EXTRACTED -> EnumSet.of(CLEANED, PII_PROCESSED, WITHDRAWN);
            case CLEANED -> EnumSet.of(PII_PROCESSED, WITHDRAWN);
            case PII_PROCESSED -> EnumSet.of(IN_REVIEW, APPROVED, WITHDRAWN);
            case IN_REVIEW -> EnumSet.of(APPROVED, REJECTED, WITHDRAWN);
            case APPROVED -> EnumSet.of(INDEXED, WITHDRAWN);
            case INDEXED -> EnumSet.of(PUBLISHED, RECALLED, WITHDRAWN);
            case PUBLISHED -> EnumSet.of(ARCHIVED, WITHDRAWN, RECALLED);
            case ARCHIVED, WITHDRAWN -> EnumSet.of(RECALLED, PURGED);
            case REJECTED, RECALLED -> EnumSet.of(PURGED);
            case PURGED -> EnumSet.noneOf(VersionStatus.class);
        };
    }

    public boolean canMoveTo(VersionStatus target) {
        return next().contains(target);
    }

    /** Whether retrieval may return chunks of a version in this status. */
    public boolean isRetrievable() {
        return this == PUBLISHED;
    }
}
