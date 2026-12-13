package io.github.muszkarol.recanta.ledger;

public class LedgerException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Code { FORBIDDEN, NOT_FOUND, INVALID, UNKNOWN_REQUEST, NOT_OWNER }

    private final Code code;

    public LedgerException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
