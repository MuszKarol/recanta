package io.github.muszkarol.recanta.models.domain;

public class ModelAccessException extends RuntimeException {

    public enum Code { FORBIDDEN, UNKNOWN_MODEL, WRONG_KIND, MODEL_NOT_ALLOWED, NO_ELIGIBLE_MODEL, INVALID }

    private final Code code;

    public ModelAccessException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
