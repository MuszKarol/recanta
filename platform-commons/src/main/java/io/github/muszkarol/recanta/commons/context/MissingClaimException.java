package io.github.muszkarol.recanta.commons.context;

public class MissingClaimException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public MissingClaimException(String claim) {
        super("Required token claim is missing or malformed: " + claim);
    }
}
