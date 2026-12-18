package io.github.muszkarol.recanta.ingestion.upload;

public class IngestionException extends RuntimeException {

    public enum Reason { FORBIDDEN, NOT_FOUND, UNSUPPORTED_TYPE, UNCHANGED, EMPTY, INVALID }

    private final Reason reason;

    public IngestionException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
