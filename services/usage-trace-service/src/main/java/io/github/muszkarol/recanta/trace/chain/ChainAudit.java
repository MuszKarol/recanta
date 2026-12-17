package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.trace.TraceException.Code;
import io.github.muszkarol.recanta.trace.TraceException;
import java.time.Clock;
import java.util.Map;

/** Verifies the tenant's chain on request and audits the check; lookups are served by trace-query-service. */
public class ChainAudit {

    public static final String VERIFY_SCOPE = "trace:verify";

    private final ChainVerifier verifier;
    private final AuditClient audit;
    private final Clock clock;

    public ChainAudit(ChainVerifier verifier, AuditClient audit, Clock clock) {
        this.verifier = verifier;
        this.audit = audit;
        this.clock = clock;
    }

    public ChainVerifier.Result verify(CallerContext caller) {
        if (!caller.hasScope(VERIFY_SCOPE)) {
            throw new TraceException(Code.FORBIDDEN, "Token lacks scope " + VERIFY_SCOPE);
        }
        ChainVerifier.Result result = verifier.verify(caller.tenantId());
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.actorType(),
                caller.subjectId(), "trace.verified",
                "tenant", caller.tenantId(), "OK", null, Map.of("rows", String.valueOf(result.checked()))));
        return result;
    }
}
