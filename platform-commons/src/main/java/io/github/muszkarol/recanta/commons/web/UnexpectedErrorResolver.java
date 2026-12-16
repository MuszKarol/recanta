package io.github.muszkarol.recanta.commons.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/**
 * Runs after every other resolver: logs what nobody handled and answers a problem without internals, so clients
 * never see the servlet container's error page. Security exceptions pass through to Spring Security.
 */
public class UnexpectedErrorResolver implements HandlerExceptionResolver, Ordered {

    private static final Logger log = LoggerFactory.getLogger(UnexpectedErrorResolver.class);

    @Override
    public @Nullable ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
            @Nullable Object handler, Exception ex) {
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException || response.isCommitted()) {
            return null;
        }
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        try {
            byte[] body = body(request.getRequestURI(), MDC.get(Problems.TRACE_ID));
            response.resetBuffer();
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setContentLength(body.length);
            response.getOutputStream().write(body);
        } catch (IOException writeFailure) {
            log.debug("Could not write the error response", writeFailure);
        }
        return new ModelAndView();
    }

    static byte[] body(String instance, @Nullable String traceId) {
        StringBuilder json = new StringBuilder()
                .append("{\"type\":\"about:blank\",\"title\":\"Internal Server Error\",\"status\":500,")
                .append("\"detail\":\"Something went wrong on our side. Try again, or report the trace id.\",")
                .append("\"code\":\"INTERNAL\",\"instance\":\"").append(escape(instance)).append('"');
        if (traceId != null && !traceId.isBlank()) {
            json.append(",\"traceId\":\"").append(escape(traceId)).append('"');
        }
        return json.append('}').toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String escape(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
