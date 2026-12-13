package io.github.muszkarol.recanta.steward.remediation;

public class RemediationException extends RuntimeException {

    public enum Code { NOT_FOUND, FORBIDDEN, CONFLICT }

    private final Code code;

    public RemediationException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
