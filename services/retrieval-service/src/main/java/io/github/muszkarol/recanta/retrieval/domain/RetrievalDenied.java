package io.github.muszkarol.recanta.retrieval.domain;

import org.jspecify.annotations.Nullable;

public class RetrievalDenied extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final DenialReason reason;

    public RetrievalDenied(DenialReason reason, String message) {
        this(reason, message, null);
    }

    public RetrievalDenied(DenialReason reason, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public DenialReason reason() {
        return reason;
    }
}
