package io.github.muszkarol.recanta.ledger;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.ProblemCode;
import io.github.muszkarol.recanta.commons.error.RecantaException;
import org.jspecify.annotations.Nullable;

public class LedgerException extends RecantaException {

    private static final long serialVersionUID = 1L;

    public enum Code implements ProblemCode {
        FORBIDDEN(ErrorKind.FORBIDDEN),
        NOT_FOUND(ErrorKind.NOT_FOUND),
        INVALID(ErrorKind.INVALID),
        UNKNOWN_REQUEST(ErrorKind.UNPROCESSABLE),
        NOT_OWNER(ErrorKind.UNPROCESSABLE);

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

    public LedgerException(Code code, String message) {
        this(code, message, null);
    }

    public LedgerException(Code code, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
