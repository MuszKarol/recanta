package io.github.muszkarol.recanta.commons.tracing;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.jspecify.annotations.Nullable;

public final class TraceIds {

    private TraceIds() {}

    public static @Nullable String current(@Nullable Tracer tracer) {
        if (tracer == null) {
            return null;
        }
        Span span = tracer.currentSpan();
        return span == null ? null : span.context().traceId();
    }
}
