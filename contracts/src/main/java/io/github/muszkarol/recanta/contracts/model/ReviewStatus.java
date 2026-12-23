package io.github.muszkarol.recanta.contracts.model;

public enum ReviewStatus {
    OPEN,
    APPROVED,
    REJECTED,
    /** The owner no longer needs the review, for example a grant revoked while pending. */
    WITHDRAWN
}
