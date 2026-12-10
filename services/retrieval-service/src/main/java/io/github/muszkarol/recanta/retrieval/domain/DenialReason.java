package io.github.muszkarol.recanta.retrieval.domain;

/** Reason codes returned to callers and written to the usage trace for denied requests. */
public enum DenialReason {
    MISSING_SCOPE,
    NO_ACCESSIBLE_SPACE,
    NO_GRANT,
    PURPOSE_NOT_ALLOWED,
    MODEL_NOT_ALLOWED,
    SPACE_FROZEN,
    NOT_FOUND,
    TRACE_UNAVAILABLE
}
