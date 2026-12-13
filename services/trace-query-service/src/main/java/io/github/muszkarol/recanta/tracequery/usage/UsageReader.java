package io.github.muszkarol.recanta.tracequery.usage;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Reads the trace; rows with a space outside {@code spaces} are left out, rows without a space are kept. */
public interface UsageReader {

    List<TraceRow> byDocument(String tenantId, String documentId, Set<String> spaces, int limit);

    List<TraceRow> bySubject(String tenantId, String subjectId, int limit);

    List<TraceRow> byRequest(String tenantId, String requestId, Set<String> spaces);

    List<TraceRow> byAgent(String tenantId, String agentId, Set<String> spaces, int limit);

    UsageStats stats(String tenantId, Set<String> spaces, Instant from, Instant to, int top);
}
