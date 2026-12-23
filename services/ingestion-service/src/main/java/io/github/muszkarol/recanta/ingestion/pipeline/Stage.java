package io.github.muszkarol.recanta.ingestion.pipeline;

/** Steps of the knowledge processing pipeline in the order a version normally passes them. */
public enum Stage {
    UPLOADED,
    EXTRACTED,
    CLEANED,
    PII_PROCESSED,
    IN_REVIEW,
    APPROVED,
    INDEXED,
    PUBLISHED,
    REJECTED,
    FAILED;

    public boolean terminal() {
        return this == PUBLISHED || this == REJECTED || this == FAILED;
    }

    /** Waiting here is a person's decision, not a service falling behind. */
    public boolean human() {
        return this == IN_REVIEW;
    }
}
