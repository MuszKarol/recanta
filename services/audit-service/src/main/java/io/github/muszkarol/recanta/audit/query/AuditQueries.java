package io.github.muszkarol.recanta.audit.query;

import io.github.muszkarol.recanta.audit.log.Anchor;
import io.github.muszkarol.recanta.audit.log.AuditEntry;
import io.github.muszkarol.recanta.audit.log.AuditLog;
import io.github.muszkarol.recanta.audit.log.AuditStore;
import io.github.muszkarol.recanta.audit.log.AuditVerifier;
import io.github.muszkarol.recanta.audit.log.ChainedEntry;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Reading the audit log is itself an action: every search and verification is appended to the log. */
public class AuditQueries {

    public static final String READ_SCOPE = "audit:read";
    static final String SERVICE = "audit-service";

    private final AuditStore store;
    private final AuditLog log;
    private final AuditVerifier verifier;
    private final int maxRows;
    private final Clock clock;

    public AuditQueries(AuditStore store, AuditLog log, AuditVerifier verifier, int maxRows, Clock clock) {
        this.store = store;
        this.log = log;
        this.verifier = verifier;
        this.maxRows = maxRows;
        this.clock = clock;
    }

    @Transactional
    public List<ChainedEntry> search(CallerContext caller, AuditFilter filter, int limit) {
        requireReader(caller);
        List<ChainedEntry> rows = store.search(caller.tenantId(), filter, Math.clamp(limit, 1, maxRows));
        Map<String, String> attributes = new LinkedHashMap<>();
        put(attributes, "actorId", filter.actorId());
        put(attributes, "actionPrefix", filter.actionPrefix());
        put(attributes, "resourceType", filter.resourceType());
        put(attributes, "resourceId", filter.resourceId());
        put(attributes, "service", filter.service());
        put(attributes, "from", filter.from());
        put(attributes, "to", filter.to());
        put(attributes, "beforeSeq", filter.beforeSeq());
        attributes.put("rows", Integer.toString(rows.size()));
        record(caller, "audit.searched", "audit_log", caller.tenantId(), attributes);
        return rows;
    }

    @Transactional
    public AuditVerifier.Result verify(CallerContext caller) {
        requireReader(caller);
        AuditVerifier.Result result = verifier.verify(caller.tenantId());
        record(caller, "audit.verified", "audit_log", caller.tenantId(), Map.of(
                "checked", Long.toString(result.checked()), "intact", Boolean.toString(result.intact())));
        return result;
    }

    @Transactional(readOnly = true)
    public List<Anchor> anchors(CallerContext caller, int limit) {
        requireReader(caller);
        return store.anchors(caller.tenantId(), Math.clamp(limit, 1, maxRows));
    }

    private void requireReader(CallerContext caller) {
        if (!caller.hasScope(READ_SCOPE)) {
            throw new AuditAccessException("Token lacks scope " + READ_SCOPE);
        }
    }

    private void record(CallerContext caller, String action, String type, String id, Map<String, String> attrs) {
        Instant now = clock.instant();
        log.append(new AuditEntry(caller.tenantId(), Ids.newId("aud", now), now, SERVICE, caller.actorType(),
                caller.subjectId(), action, type, id, "ALLOW", null, attrs));
    }

    private static void put(Map<String, String> attributes, String key, @Nullable Object value) {
        if (value != null) {
            attributes.put(key, value.toString());
        }
    }
}
