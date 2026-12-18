package io.github.muszkarol.recanta.commons.web;

import java.sql.SQLException;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Database refusals caused by the request itself are client errors, not server errors. */
@RestControllerAdvice
public class JdbcProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(JdbcProblemHandler.class);

    /** Value too long, a character PostgreSQL cannot store such as NUL, or one the encoding cannot hold. */
    private static final Set<String> UNSTORABLE_TEXT = Set.of("22001", "22021", "22P05");

    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail duplicate(DuplicateKeyException e) {
        log.info("Rejected a duplicate write: {}", e.getMostSpecificCause().getMessage());
        ProblemDetail problem = Problems.of(HttpStatus.CONFLICT, "The request conflicts with data that already exists");
        problem.setProperty("code", "CONFLICT");
        return problem;
    }

    /** Rethrowing the same exception leaves any other integrity violation to the remaining resolvers. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail unstorable(DataIntegrityViolationException e) {
        String state = sqlState(e);
        if (state == null || !UNSTORABLE_TEXT.contains(state)) {
            throw e;
        }
        log.info("Rejected text the database cannot store ({})", state);
        ProblemDetail problem = Problems.of(HttpStatus.BAD_REQUEST,
                "The request contains text that is too long or has characters that cannot be stored");
        problem.setProperty("code", "INVALID");
        return problem;
    }

    private static @Nullable String sqlState(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
