package io.github.muszkarol.recanta.audit.query;

public class AuditAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AuditAccessException(String message) {
        super(message);
    }
}
