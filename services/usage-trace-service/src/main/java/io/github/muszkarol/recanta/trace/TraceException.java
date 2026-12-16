package io.github.muszkarol.recanta.trace;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.ProblemCode;
import io.github.muszkarol.recanta.commons.error.RecantaException;

public class TraceException extends RecantaException {

    private static final long serialVersionUID = 1L;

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

    public TraceException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
