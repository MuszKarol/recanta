package io.github.muszkarol.recanta.commons.error;

/**
 * What went wrong, independent of the transport; the web layer maps each kind to its HTTP status. A kind is also a
 * code of its own for exceptions that need no finer one.
 */
public enum ErrorKind implements ProblemCode {
    INVALID(400),
    FORBIDDEN(403),
    NOT_FOUND(404),
    CONFLICT(409),
    GONE(410),
    UNPROCESSABLE(422),
    INTERNAL(500),
    BAD_GATEWAY(502),
    UNAVAILABLE(503);

    private final int httpStatus;

    ErrorKind(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }

    @Override
    public ErrorKind kind() {
        return this;
    }
}
