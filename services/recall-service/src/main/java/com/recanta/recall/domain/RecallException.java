package com.recanta.recall.domain;

import com.recanta.commons.error.ErrorKind;
import com.recanta.commons.error.ProblemCode;
import com.recanta.commons.error.RecantaException;
import org.jspecify.annotations.Nullable;

public class RecallException extends RecantaException {

    public enum Code implements ProblemCode {
        FORBIDDEN(ErrorKind.FORBIDDEN),
        NOT_FOUND(ErrorKind.NOT_FOUND),
        INVALID(ErrorKind.INVALID),
        CONFLICT(ErrorKind.CONFLICT);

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

    public RecallException(Code code, String message) {
        this(code, message, null);
    }

    public RecallException(Code code, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
