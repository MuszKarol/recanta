package io.github.muszkarol.recanta.knowledge;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class RelayExceptionHandler {

    @ExceptionHandler(Relay.UpstreamUnavailable.class)
    ProblemDetail unavailable(Relay.UpstreamUnavailable e) {
        return e.problem();
    }
}
