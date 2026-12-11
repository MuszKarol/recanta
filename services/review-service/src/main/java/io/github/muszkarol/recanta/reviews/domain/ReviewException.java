package io.github.muszkarol.recanta.reviews.domain;

public class ReviewException extends RuntimeException {

    public enum Code {
        NOT_FOUND,
        FORBIDDEN,
        CONFLICT,
        INVALID
    }

    private final Code code;

    public ReviewException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
