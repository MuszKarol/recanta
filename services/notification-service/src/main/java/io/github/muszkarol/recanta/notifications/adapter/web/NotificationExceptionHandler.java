package io.github.muszkarol.recanta.notifications.adapter.web;

import io.github.muszkarol.recanta.notifications.domain.NotificationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class NotificationExceptionHandler {

    @ExceptionHandler(NotificationException.class)
    ProblemDetail handle(NotificationException e) {
        HttpStatus status = switch (e.code()) {
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND, NO_APPROVED_TEMPLATE -> HttpStatus.NOT_FOUND;
            case INVALID -> HttpStatus.BAD_REQUEST;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setProperty("code", e.code().name());
        return problem;
    }
}
