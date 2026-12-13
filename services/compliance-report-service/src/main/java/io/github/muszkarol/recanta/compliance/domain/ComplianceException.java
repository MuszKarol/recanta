package io.github.muszkarol.recanta.compliance.domain;

public class ComplianceException extends RuntimeException {

    /** GONE: a record whose archived file no longer exists; INTEGRITY: an archived file that fails its hash. */
    public enum Code { FORBIDDEN, NOT_FOUND, INVALID, CONFLICT, GONE, INTEGRITY }

    private final Code code;

    public ComplianceException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
