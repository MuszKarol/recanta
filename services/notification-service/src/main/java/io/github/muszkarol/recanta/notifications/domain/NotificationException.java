package io.github.muszkarol.recanta.notifications.domain;

public class NotificationException extends RuntimeException {

    public enum Code { FORBIDDEN, NOT_FOUND, INVALID, CONFLICT, NO_APPROVED_TEMPLATE }

    private final Code code;

    public NotificationException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
