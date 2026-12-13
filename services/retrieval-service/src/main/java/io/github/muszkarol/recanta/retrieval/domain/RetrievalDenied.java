package io.github.muszkarol.recanta.retrieval.domain;

public class RetrievalDenied extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final DenialReason reason;

    public RetrievalDenied(DenialReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public DenialReason reason() {
        return reason;
    }
}
