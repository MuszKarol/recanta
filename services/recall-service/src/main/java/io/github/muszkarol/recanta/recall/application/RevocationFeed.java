package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.application.port.out.RecallWorkflows;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import io.github.muszkarol.recanta.recall.domain.RecallException.Code;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import io.github.muszkarol.recanta.recall.domain.RevocationStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Agent side: the pull revocation list and acknowledgements. An agent sees only its own entries. */
@Transactional
public class RevocationFeed {

    public static final String READ_SCOPE = "knowledge:search";
    public static final String ACK_SCOPE = "knowledge:report";

    public record Page(List<Revocation> items, @Nullable String nextCursor) {}

    private final RecallRepository recalls;
    private final RecallWorkflows workflows;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final Clock clock;
    private final int pageSize;

    public RevocationFeed(RecallRepository recalls, RecallWorkflows workflows, DomainEventPublisher events,
            AuditClient audit, Clock clock, int pageSize) {
        this.recalls = recalls;
        this.workflows = workflows;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
        this.pageSize = pageSize;
    }

    @Transactional(readOnly = true)
    public Page since(CallerContext caller, @Nullable String cursor) {
        require(caller, READ_SCOPE);
        List<Revocation> items = recalls.revocationsForAgent(caller.tenantId(), caller.agentId(), cursor, pageSize);
        String next = items.isEmpty() ? cursor : items.getLast().revocationId();
        return new Page(items, next);
    }

    public Revocation ack(CallerContext caller, String revocationId, int removedCount) {
        require(caller, ACK_SCOPE);
        if (removedCount < 0) {
            throw new RecallException(Code.INVALID, "removedCount must not be negative");
        }
        Revocation revocation = recalls.findRevocation(caller.tenantId(), revocationId)
                .filter(r -> r.agentId().equals(caller.agentId()))
                .orElseThrow(() -> new RecallException(Code.NOT_FOUND, "Revocation " + revocationId + " not found"));
        if (revocation.status() == RevocationStatus.ACKED) {
            return revocation;
        }
        Instant now = clock.instant();
        Revocation acked = revocation.acked(removedCount, now);
        recalls.save(acked);
        var payload = new RevocationAcked(acked.tenantId(), revocationId, acked.agentId(), removedCount, now);
        events.publish(Topics.REVOCATION_ACKED,
                EventEnvelope.of("revocation.acked", acked.tenantId(), null, payload, now));
        audit.record(new AuditEvent(now, caller.tenantId(), "AGENT", caller.agentId(), "revocation.acked",
                "revocation", revocationId, "OK", null, Map.of("recallId", acked.recallId(),
                        "removedCount", Integer.toString(removedCount), "late",
                        Boolean.toString(revocation.status() == RevocationStatus.OVERDUE))));
        workflows.revocationAcked(acked.recallId(), revocationId);
        return acked;
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.hasScope(scope)) {
            throw new RecallException(Code.FORBIDDEN, "Token lacks scope " + scope);
        }
    }
}
