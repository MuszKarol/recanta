package io.github.muszkarol.recanta.steward.remediation;

/**
 * UNCHANGED: the answer from the replacement says the same; CHANGED: it differs and waits for review;
 * NO_REPLACEMENT: the replacement holds nothing the original caller may read for the question;
 * NO_CONTENT: the tenant stores no text for the answer; DENIED: the original caller lost access.
 */
public enum ItemOutcome {
    UNCHANGED, CHANGED, NO_REPLACEMENT, NO_CONTENT, DENIED, FAILED
}
