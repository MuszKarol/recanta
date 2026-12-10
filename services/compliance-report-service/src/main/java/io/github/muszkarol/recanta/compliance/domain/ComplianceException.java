package io.github.muszkarol.recanta.compliance.domain;

public class ComplianceException extends RuntimeException {

    public enum Code { FORBIDDEN, NOT_FOUND, INVALID, CONFLICT }

    private final Code code;

    public ComplianceException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
