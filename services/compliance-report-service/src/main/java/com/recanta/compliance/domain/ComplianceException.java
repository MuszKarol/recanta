package com.recanta.compliance.domain;

import com.recanta.commons.error.ErrorKind;
import com.recanta.commons.error.ProblemCode;
import com.recanta.commons.error.RecantaException;

public class ComplianceException extends RecantaException {

    /** GONE: a record whose archived file no longer exists; INTEGRITY: an archived file that fails its hash. */
    public enum Code implements ProblemCode {
        FORBIDDEN(ErrorKind.FORBIDDEN),
        NOT_FOUND(ErrorKind.NOT_FOUND),
        INVALID(ErrorKind.INVALID),
        CONFLICT(ErrorKind.CONFLICT),
        GONE(ErrorKind.GONE),
        INTEGRITY(ErrorKind.INTERNAL);

        private final ErrorKind kind;

        Code(ErrorKind kind) {
            this.kind = kind;
        }

        @Override
        public ErrorKind kind() {
            return kind;
        }
    }

    private final Code code;

    public ComplianceException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
