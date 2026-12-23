package io.github.muszkarol.recanta.commons.web;

import io.github.muszkarol.recanta.commons.context.MissingClaimException;
import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.RecantaException;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns domain exceptions and Spring MVC errors into RFC 9457 problem responses. Clients get the domain
 * {@code code}, field errors for invalid input and a trace id, never a stack trace.
 */
@RestControllerAdvice
public class RecantaProblemHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(RecantaProblemHandler.class);

    @ExceptionHandler(RecantaException.class)
    ProblemDetail domain(RecantaException e) {
        ErrorKind kind = e.code().kind();
        if (kind == ErrorKind.INTERNAL) {
            log.error("Request failed: {}", e.getMessage(), e);
        }
        ProblemDetail problem = Problems.of(HttpStatus.valueOf(kind.httpStatus()), e.getMessage());
        problem.setProperty("code", e.code().name());
        return problem;
    }

    @ExceptionHandler(ResourceAccessException.class)
    ProblemDetail upstreamUnreachable(ResourceAccessException e) {
        log.warn("A downstream service is not reachable: {}", e.getMessage());
        ProblemDetail problem = Problems.of(HttpStatus.SERVICE_UNAVAILABLE,
                "A service this request depends on is not reachable right now. Try again in a few seconds.");
        problem.setProperty("code", "UPSTREAM_UNAVAILABLE");
        return problem;
    }

    @ExceptionHandler(MissingClaimException.class)
    ResponseEntity<ProblemDetail> invalidToken(MissingClaimException e) {
        log.warn("Refused a token: {}", e.getMessage());
        ProblemDetail problem = Problems.of(HttpStatus.UNAUTHORIZED, "The access token lacks a required claim");
        problem.setProperty("code", "INVALID_TOKEN");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"")
                .body(problem);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(RecantaProblemHandler::fieldError)
                .toList();
        ProblemDetail problem = ex.getBody();
        problem.setDetail(errors.isEmpty() ? "The request is not valid" : "Some fields are not valid");
        problem.setProperty("code", "INVALID");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(@Nullable Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            Problems.withTraceId(problem);
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private static Map<String, String> fieldError(FieldError error) {
        String message = error.getDefaultMessage();
        return Map.of("field", error.getField(), "message", message == null ? "is not valid" : message);
    }
}
