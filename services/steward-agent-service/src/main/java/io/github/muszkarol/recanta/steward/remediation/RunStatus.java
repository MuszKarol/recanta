package io.github.muszkarol.recanta.steward.remediation;

/**
 * QUEUED waits for the worker; PROPOSED waits for review; NOTHING_TO_CORRECT found no answer that changed or
 * failed; SKIPPED had nothing to work with, such as no replacement version.
 */
public enum RunStatus {
    QUEUED, PROPOSED, NOTHING_TO_CORRECT, APPROVED, REJECTED, SKIPPED, FAILED;

    public boolean decidable() {
        return this == PROPOSED;
    }
}
