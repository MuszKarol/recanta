package io.github.muszkarol.recanta.revocations.domain;

public class FeedException extends RuntimeException {

    public enum Code { FORBIDDEN, NOT_FOUND, INVALID }

    private final Code code;

    public FeedException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
