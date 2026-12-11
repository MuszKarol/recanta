package io.github.muszkarol.recanta.access.domain;

/** Codes shared with retrieval-service, which returns them to agents and writes them to the usage trace. */
public enum DenialReason {
    NO_ACCESSIBLE_SPACE,
    AGENT_BLOCKED,
    SPACE_FROZEN,
    NO_GRANT,
    PURPOSE_NOT_ALLOWED,
    MODEL_NOT_ALLOWED,
    /** Explanations only: the document is classified above what the request may read. */
    ABOVE_MAX_LEVEL
}
