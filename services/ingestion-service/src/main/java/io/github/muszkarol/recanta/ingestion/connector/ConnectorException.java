package io.github.muszkarol.recanta.ingestion.connector;

public class ConnectorException extends RuntimeException {

    public enum Reason { INVALID, FORBIDDEN, NOT_FOUND, REMOTE }

    private final Reason reason;

    public ConnectorException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public ConnectorException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
