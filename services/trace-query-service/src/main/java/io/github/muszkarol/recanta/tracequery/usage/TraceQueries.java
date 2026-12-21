package io.github.muszkarol.recanta.tracequery.usage;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.tracequery.TraceQueryException.Code;
import io.github.muszkarol.recanta.tracequery.TraceQueryException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Who used which knowledge. Auditors and space owners see their spaces, a person sees what was retrieved on
 * their behalf, the DPO sees everything about a person (GDPR Art. 15). Every query is itself audited.
 */
public class TraceQueries {

    public static final String READ_SCOPE = "trace:read";
    public static final String SUBJECT_SCOPE = "trace:subject";

    private static final Duration DEFAULT_STATS_RANGE = Duration.ofDays(7);

    private final UsageReader reader;
    private final Relations relations;
    private final AuditClient audit;
    private final Clock clock;
    private final int maxRows;
    private final Duration maxStatsRange;
    private final int topEntries;

    public TraceQueries(UsageReader reader, Relations relations, AuditClient audit, Clock clock, int maxRows,
            Duration maxStatsRange, int topEntries) {
        this.reader = reader;
        this.relations = relations;
        this.audit = audit;
        this.clock = clock;
        this.maxRows = maxRows;
        this.maxStatsRange = maxStatsRange;
        this.topEntries = topEntries;
    }

    public List<TraceRow> documentUsage(CallerContext caller, String documentId) {
        require(caller, READ_SCOPE);
        List<TraceRow> rows = reader.byDocument(caller.tenantId(), documentId, visibleSpaces(caller), maxRows);
        record(caller, "trace.document_usage", "document", documentId, Map.of("rows", rows.size()));
        return rows;
    }

    public List<TraceRow> subjectUsage(CallerContext caller, String subjectId) {
        if (!subjectId.equals(caller.subjectId())) {
            require(caller, SUBJECT_SCOPE);
        }
        List<TraceRow> rows = reader.bySubject(caller.tenantId(), subjectId, maxRows);
        record(caller, "trace.subject_usage", "subject", subjectId, Map.of("rows", rows.size()));
        return rows;
    }

    public List<TraceRow> request(CallerContext caller, String requestId) {
        require(caller, READ_SCOPE);
        List<TraceRow> rows = reader.byRequest(caller.tenantId(), requestId, visibleSpaces(caller));
        record(caller, "trace.request", "request", requestId, Map.of("rows", rows.size()));
        return rows;
    }

    public List<TraceRow> agentUsage(CallerContext caller, String agentId) {
        require(caller, READ_SCOPE);
        List<TraceRow> rows = reader.byAgent(caller.tenantId(), agentId, visibleSpaces(caller), maxRows);
        record(caller, "trace.agent_usage", "agent", agentId, Map.of("rows", rows.size()));
        return rows;
    }

    public UsageStats stats(CallerContext caller, @Nullable Instant from, @Nullable Instant to) {
        require(caller, READ_SCOPE);
        Instant end = to == null ? clock.instant() : to;
        Instant start = from == null ? end.minus(DEFAULT_STATS_RANGE) : from;
        if (!start.isBefore(end) || Duration.between(start, end).compareTo(maxStatsRange) > 0) {
            throw new TraceQueryException(Code.INVALID,
                    "from must be before to and the period at most " + maxStatsRange.toDays() + " days");
        }
        UsageStats stats = reader.stats(caller.tenantId(), visibleSpaces(caller), start, end, topEntries);
        record(caller, "trace.stats", "tenant", caller.tenantId(), Map.of("from", start, "to", end));
        return stats;
    }

    private Set<String> visibleSpaces(CallerContext caller) {
        String user = RelationTuple.user(caller.subjectId());
        Set<String> spaces = new HashSet<>(relations.listObjects(user, "auditor", "space"));
        spaces.addAll(relations.listObjects(user, "owner", "space"));
        return spaces;
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.hasScope(scope)) {
            throw new TraceQueryException(Code.FORBIDDEN, "Token lacks scope " + scope);
        }
    }

    private void record(CallerContext caller, String action, String type, String id, Map<String, Object> attrs) {
        Map<String, String> text = new TreeMap<>();
        attrs.forEach((k, v) -> text.put(k, String.valueOf(v)));
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.actorType(),
                caller.subjectId(), action, type, id,
                "OK", null, text));
    }
}
