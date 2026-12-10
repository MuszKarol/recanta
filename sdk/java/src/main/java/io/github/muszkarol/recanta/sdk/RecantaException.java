package io.github.muszkarol.recanta.sdk;

import org.jspecify.annotations.Nullable;

/** An error response from Recanta, with the problem code when the server sent one. */
public class RecantaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final @Nullable String code;

    public RecantaException(int status, @Nullable String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public RecantaException(String message, Throwable cause) {
        super(message, cause);
        this.status = 0;
        this.code = null;
    }

    /** HTTP status; 0 when the server was not reached. */
    public int status() {
        return status;
    }

    /** Problem code such as {@code NO_GRANT} or {@code FORBIDDEN}, when present. */
    public @Nullable String code() {
        return code;
    }
}
