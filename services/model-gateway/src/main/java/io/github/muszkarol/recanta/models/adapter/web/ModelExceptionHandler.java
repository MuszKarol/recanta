package io.github.muszkarol.recanta.models.adapter.web;

import io.github.muszkarol.recanta.models.application.ModelUnavailableException;
import io.github.muszkarol.recanta.models.domain.ModelAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ModelExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ModelExceptionHandler.class);

    @ExceptionHandler(ModelAccessException.class)
    ProblemDetail denied(ModelAccessException e) {
        HttpStatus status = switch (e.code()) {
            case FORBIDDEN, MODEL_NOT_ALLOWED, NO_ELIGIBLE_MODEL -> HttpStatus.FORBIDDEN;
            case UNKNOWN_MODEL -> HttpStatus.NOT_FOUND;
            case WRONG_KIND, INVALID -> HttpStatus.BAD_REQUEST;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setProperty("code", e.code().name());
        return problem;
    }

    @ExceptionHandler(ModelUnavailableException.class)
    ProblemDetail unavailable(ModelUnavailableException e) {
        LOG.warn("Model call failed: {}", e.getMessage());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "The model is unavailable");
        problem.setProperty("code", "MODEL_UNAVAILABLE");
        return problem;
    }
}
