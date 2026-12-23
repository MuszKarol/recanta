package com.recanta.audit.query;

import com.recanta.commons.error.ErrorKind;
import com.recanta.commons.error.RecantaException;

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
