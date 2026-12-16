package io.github.muszkarol.recanta.access.application;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.ProblemCode;
import io.github.muszkarol.recanta.commons.error.RecantaException;

public class AccessException extends RecantaException {

    private static final long serialVersionUID = 1L;

    public enum Code implements ProblemCode {
        NOT_FOUND(ErrorKind.NOT_FOUND),
        FORBIDDEN(ErrorKind.FORBIDDEN),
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

    public AccessException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
