package io.github.muszkarol.recanta.commons.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** A unique constraint hit by a concurrent or repeated request is a conflict, not a server error. */
@RestControllerAdvice
public class JdbcProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(JdbcProblemHandler.class);

    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail duplicate(DuplicateKeyException e) {
        log.info("Rejected a duplicate write: {}", e.getMostSpecificCause().getMessage());
        ProblemDetail problem = Problems.of(HttpStatus.CONFLICT, "The request conflicts with data that already exists");
        problem.setProperty("code", "CONFLICT");
        return problem;
    }
}
