package io.github.muszkarol.recanta.retrieval.domain;

public class GrantException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Code { NOT_FOUND, FORBIDDEN, CONFLICT, INVALID }

    private final Code code;

    public GrantException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
