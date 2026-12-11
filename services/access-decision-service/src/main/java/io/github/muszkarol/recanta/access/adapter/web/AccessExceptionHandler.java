package io.github.muszkarol.recanta.access.adapter.web;

import io.github.muszkarol.recanta.access.application.AccessException;
import io.github.muszkarol.recanta.access.application.port.PolicyEngine.PolicyUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class AccessExceptionHandler {

    @ExceptionHandler(AccessException.class)
    ProblemDetail access(AccessException e) {
        HttpStatus status = switch (e.code()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case INVALID -> HttpStatus.BAD_REQUEST;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setProperty("code", e.code().name());
        return problem;
    }

    /** Callers fail closed on 503. */
    @ExceptionHandler(PolicyUnavailableException.class)
    ProblemDetail policy(PolicyUnavailableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}
