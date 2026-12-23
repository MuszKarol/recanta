package io.github.muszkarol.recanta.access.adapter.web;

import io.github.muszkarol.recanta.access.application.port.PolicyEngine.PolicyUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class AccessExceptionHandler {

    /** Callers fail closed on 503. */
    @ExceptionHandler(PolicyUnavailableException.class)
    ProblemDetail policy(PolicyUnavailableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}
