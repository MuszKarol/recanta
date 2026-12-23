package io.github.muszkarol.recanta.catalog.domain;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.ProblemCode;
import io.github.muszkarol.recanta.commons.error.RecantaException;

public class CatalogException extends RecantaException {

    public enum Code implements ProblemCode {
        NOT_FOUND(ErrorKind.NOT_FOUND),
        FORBIDDEN(ErrorKind.FORBIDDEN),
        CONFLICT(ErrorKind.CONFLICT),
        INVALID_ROLE(ErrorKind.INVALID);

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

    public CatalogException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }

    public static CatalogException notFound(String what, String id) {
        return new CatalogException(Code.NOT_FOUND, what + " not found: " + id);
    }

    public static CatalogException forbidden(String message) {
        return new CatalogException(Code.FORBIDDEN, message);
    }

    public static CatalogException conflict(String message) {
        return new CatalogException(Code.CONFLICT, message);
    }
}
