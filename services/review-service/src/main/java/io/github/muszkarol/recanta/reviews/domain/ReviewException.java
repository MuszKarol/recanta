package io.github.muszkarol.recanta.reviews.domain;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.ProblemCode;
import io.github.muszkarol.recanta.commons.error.RecantaException;

public class ReviewException extends RecantaException {

    public enum Code implements ProblemCode {
        NOT_FOUND(ErrorKind.NOT_FOUND),
        FORBIDDEN(ErrorKind.FORBIDDEN),
        CONFLICT(ErrorKind.CONFLICT),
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

    public ReviewException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
