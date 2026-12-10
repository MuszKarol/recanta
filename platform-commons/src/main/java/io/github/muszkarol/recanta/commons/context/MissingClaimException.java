package io.github.muszkarol.recanta.commons.context;

public class MissingClaimException extends RuntimeException {

    public MissingClaimException(String claim) {
        super("Required token claim is missing: " + claim);
    }
}
