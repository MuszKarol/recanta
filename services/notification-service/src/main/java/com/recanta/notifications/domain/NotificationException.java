package com.recanta.notifications.domain;

import com.recanta.commons.error.ErrorKind;
import com.recanta.commons.error.ProblemCode;
import com.recanta.commons.error.RecantaException;

public class NotificationException extends RecantaException {

    public enum Code implements ProblemCode {
        FORBIDDEN(ErrorKind.FORBIDDEN),
        NOT_FOUND(ErrorKind.NOT_FOUND),
        INVALID(ErrorKind.INVALID),
        CONFLICT(ErrorKind.CONFLICT),
        NO_APPROVED_TEMPLATE(ErrorKind.NOT_FOUND);

        private final ErrorKind kind;

        Code(ErrorKind kind) {
            this.kind = kind;
        }

        @Override
        public ErrorKind kind() {
            return kind;
        }
    }

    private final Code code;

    public NotificationException(Code code, String message) {
        super(message);
        this.code = code;
    }

    @Override
    public Code code() {
        return code;
    }
}
