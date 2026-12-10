package io.github.muszkarol.recanta.catalog.domain;

import io.github.muszkarol.recanta.commons.context.Classification;

/**
 * @param reviewRequired every version waits for a steward, whatever its classification
 * @param autoApproveMax highest classification an automatic rule may approve; Confidential and above never qualify
 */
public record ReviewPolicy(boolean reviewRequired, Classification autoApproveMax) {

    public static ReviewPolicy strict() {
        return new ReviewPolicy(true, Classification.PUBLIC);
    }

    public boolean needsHumanReview(Classification classification, int suspiciousInstructions) {
        return reviewRequired
                || classification.requiresHumanReview()
                || classification.level() > autoApproveMax.level()
                || suspiciousInstructions > 0;
    }

    /** Restricted content needs two different approvers (four-eyes principle). */
    public int requiredApprovals(Classification classification) {
        return classification == Classification.RESTRICTED ? 2 : 1;
    }
}
