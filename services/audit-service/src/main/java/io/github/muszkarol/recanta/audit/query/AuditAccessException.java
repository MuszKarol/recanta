package io.github.muszkarol.recanta.audit.query;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.RecantaException;

public class AuditAccessException extends RecantaException {

    private static final long serialVersionUID = 1L;

    public AuditAccessException(String message) {
        super(message);
    }

    @Override
    public ErrorKind code() {
        return ErrorKind.FORBIDDEN;
    }
}
