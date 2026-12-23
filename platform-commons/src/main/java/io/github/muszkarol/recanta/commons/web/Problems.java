package io.github.muszkarol.recanta.commons.web;

import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

final class Problems {

    static final String TRACE_ID = "traceId";

    private Problems() {}

    static ProblemDetail of(HttpStatusCode status, String detail) {
        return withTraceId(ProblemDetail.forStatusAndDetail(status, detail));
    }

    /** Lets support find the request in the logs from the response a user reports. */
    static ProblemDetail withTraceId(ProblemDetail problem) {
        String traceId = MDC.get(TRACE_ID);
        if (traceId != null && !traceId.isBlank()) {
            problem.setProperty(TRACE_ID, traceId);
        }
        return problem;
    }
}
