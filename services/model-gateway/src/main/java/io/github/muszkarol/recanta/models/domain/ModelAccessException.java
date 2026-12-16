package io.github.muszkarol.recanta.models.domain;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.ProblemCode;
import io.github.muszkarol.recanta.commons.error.RecantaException;

public class ModelAccessException extends RecantaException {

    public enum Code implements ProblemCode {
        FORBIDDEN(ErrorKind.FORBIDDEN),
        UNKNOWN_MODEL(ErrorKind.NOT_FOUND),
        WRONG_KIND(ErrorKind.INVALID),
        MODEL_NOT_ALLOWED(ErrorKind.FORBIDDEN),
        NO_ELIGIBLE_MODEL(ErrorKind.FORBIDDEN),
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

    public ModelAccessException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
