package io.github.muszkarol.recanta.tracequery;

public class TraceQueryException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Code { FORBIDDEN, INVALID }

    private final Code code;

    public TraceQueryException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
