package io.github.muszkarol.recanta.trace.query;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.ChainedRecord;
import io.github.muszkarol.recanta.trace.chain.TraceStore;
import io.github.muszkarol.recanta.trace.TraceException;
import io.github.muszkarol.recanta.trace.TraceException.Code;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Who used which knowledge. Auditors and space owners see their spaces, a person sees what was retrieved on
 * their behalf, the DPO sees everything about a person (GDPR Art. 15). Every query is itself audited.
 */
public class TraceQueryService {

    public static final String READ_SCOPE = "trace:read";
    public static final String SUBJECT_SCOPE = "trace:subject";
    public static final String VERIFY_SCOPE = "trace:verify";

    private final TraceStore store;
    private final ChainVerifier verifier;
    private final Relations relations;
    private final AuditClient audit;
    private final Clock clock;
    private final int maxRows;

    public TraceQueryService(TraceStore store, ChainVerifier verifier, Relations relations, AuditClient audit,
            Clock clock, int maxRows) {
        this.store = store;
        this.verifier = verifier;
        this.relations = relations;
        this.audit = audit;
        this.clock = clock;
        this.maxRows = maxRows;
    }

    public List<ChainedRecord> documentUsage(CallerContext caller, String documentId) {
        require(caller, READ_SCOPE);
        Set<String> spaces = visibleSpaces(caller);
        List<ChainedRecord> rows = store.byDocument(caller.tenantId(), documentId, maxRows).stream()
                .filter(r -> spaces.contains(r.record().spaceId())).toList();
        record(caller, "trace.document_usage", "document", documentId, rows.size());
        return rows;
    }

    public List<ChainedRecord> subjectUsage(CallerContext caller, String subjectId) {
        if (!subjectId.equals(caller.subjectId())) {
            require(caller, SUBJECT_SCOPE);
        }
        List<ChainedRecord> rows = store.bySubject(caller.tenantId(), subjectId, maxRows);
        record(caller, "trace.subject_usage", "subject", subjectId, rows.size());
        return rows;
    }

    public List<ChainedRecord> request(CallerContext caller, String requestId) {
        require(caller, READ_SCOPE);
        Set<String> spaces = visibleSpaces(caller);
        List<ChainedRecord> rows = store.byRequest(caller.tenantId(), requestId).stream()
                .filter(r -> r.record().spaceId() == null || spaces.contains(r.record().spaceId())).toList();
        record(caller, "trace.request", "request", requestId, rows.size());
        return rows;
    }

    public ChainVerifier.Result verify(CallerContext caller) {
        require(caller, VERIFY_SCOPE);
        ChainVerifier.Result result = verifier.verify(caller.tenantId());
        record(caller, "trace.verified", "tenant", caller.tenantId(), (int) result.checked());
        return result;
    }

    private Set<String> visibleSpaces(CallerContext caller) {
        String user = RelationTuple.user(caller.subjectId());
        Set<String> spaces = new HashSet<>(relations.listObjects(user, "auditor", "space"));
        spaces.addAll(relations.listObjects(user, "owner", "space"));
        return spaces;
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.hasScope(scope)) {
            throw new TraceException(Code.FORBIDDEN, "Token lacks scope " + scope);
        }
    }

    private void record(CallerContext caller, String action, String type, String id, int rows) {
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), "USER", caller.subjectId(), action, type, id,
                "OK", null, Map.of("rows", String.valueOf(rows))));
    }
}
