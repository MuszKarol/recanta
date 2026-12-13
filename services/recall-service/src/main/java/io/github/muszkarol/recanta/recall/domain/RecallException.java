package io.github.muszkarol.recanta.recall.domain;

public class RecallException extends RuntimeException {

    public enum Code { FORBIDDEN, NOT_FOUND, INVALID, CONFLICT }

    private final Code code;

    public RecallException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
