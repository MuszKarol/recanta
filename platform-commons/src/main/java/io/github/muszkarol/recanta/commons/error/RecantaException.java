package io.github.muszkarol.recanta.commons.error;

import org.jspecify.annotations.Nullable;

/** Base of the services' domain exceptions; the shared web handler turns each into a problem response. */
public abstract class RecantaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    protected RecantaException(String message) {
        super(message);
    }

    protected RecantaException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }

    public abstract ProblemCode code();
}
