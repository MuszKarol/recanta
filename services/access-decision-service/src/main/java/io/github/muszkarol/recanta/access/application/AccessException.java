package io.github.muszkarol.recanta.access.application;

public class AccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Code { NOT_FOUND, FORBIDDEN, INVALID }

    private final Code code;

    public AccessException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
