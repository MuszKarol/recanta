package io.github.muszkarol.recanta.lineage;

public class LineageException extends RuntimeException {

    public enum Code { FORBIDDEN, NOT_FOUND, INVALID }

    private final Code code;

    public LineageException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
