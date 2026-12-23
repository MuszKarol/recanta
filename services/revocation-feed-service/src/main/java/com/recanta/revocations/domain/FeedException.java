package com.recanta.revocations.domain;

import com.recanta.commons.error.ErrorKind;
import com.recanta.commons.error.ProblemCode;
import com.recanta.commons.error.RecantaException;

public class FeedException extends RecantaException {

    public enum Code implements ProblemCode {
        FORBIDDEN(ErrorKind.FORBIDDEN),
        NOT_FOUND(ErrorKind.NOT_FOUND),
        INVALID(ErrorKind.INVALID);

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

    public FeedException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
