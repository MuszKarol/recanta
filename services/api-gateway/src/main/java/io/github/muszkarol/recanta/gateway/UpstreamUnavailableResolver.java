package io.github.muszkarol.recanta.gateway;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/**
 * Answers 503 with a problem body when a route cannot reach its service, instead of the generic 500 the servlet
 * container would send. Clients can tell a restarting service from a failing one and retry.
 */
class UpstreamUnavailableResolver implements HandlerExceptionResolver, Ordered {

    static final String RETRY_AFTER_SECONDS = "5";

    private static final Logger log = LoggerFactory.getLogger(UpstreamUnavailableResolver.class);

    private static final byte[] BODY = """
            {"type":"about:blank","title":"Service Unavailable","status":503,\
            "detail":"The service is not reachable right now. Try again in a few seconds."}"""
            .getBytes(StandardCharsets.UTF_8);

    @Override
    public @Nullable ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
            @Nullable Object handler, Exception ex) {
        if (!(ex instanceof ResourceAccessException) || response.isCommitted()) {
            return null;
        }
        log.warn("Upstream not reachable for {} {}: {}", request.getMethod(), request.getRequestURI(),
                ex.getMessage());
        try {
            response.resetBuffer();
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setContentLength(BODY.length);
            response.getOutputStream().write(BODY);
        } catch (IOException writeFailure) {
            log.debug("Could not write the 503 response", writeFailure);
        }
        return new ModelAndView();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
