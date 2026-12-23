package io.github.muszkarol.recanta.tracequery.usage;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Usage in the caller's spaces over a period; denials carry no space and are not counted. */
public record UsageStats(
        Instant from,
        Instant to,
        Map<String, Long> byType,
        List<AgentUsage> agents,
        List<DocumentUsage> documents) {

    public record AgentUsage(String agentId, long requests, long retrieved, long cited) {}

    public record DocumentUsage(@Nullable String spaceId, String documentId, long retrieved, long cited) {}

    public static UsageStats empty(Instant from, Instant to) {
        return new UsageStats(from, to, Map.of(), List.of(), List.of());
    }
}
