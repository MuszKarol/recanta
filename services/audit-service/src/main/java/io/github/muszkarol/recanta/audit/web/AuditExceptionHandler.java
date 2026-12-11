package io.github.muszkarol.recanta.audit.web;

import io.github.muszkarol.recanta.audit.query.AuditAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class AuditExceptionHandler {

    @ExceptionHandler
    ProblemDetail forbidden(AuditAccessException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }
}
