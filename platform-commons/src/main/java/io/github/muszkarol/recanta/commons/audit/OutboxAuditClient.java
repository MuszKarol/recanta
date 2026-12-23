package io.github.muszkarol.recanta.commons.audit;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.AuditRecorded;
import java.util.Objects;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends audit events through the service's outbox to audit-service. Inside a writable transaction the event
 * commits or rolls back with the action it records; otherwise, as in read-only queries, it gets its own.
 */
public class OutboxAuditClient implements AuditClient {

    static final String EVENT_TYPE = "audit.recorded";

    private final DomainEventPublisher events;
    private final TransactionTemplate joinOrCreate;
    private final TransactionTemplate separate;
    private final String service;

    public OutboxAuditClient(DomainEventPublisher events, PlatformTransactionManager transactions, String service) {
        this.events = events;
        this.joinOrCreate = new TransactionTemplate(transactions);
        this.separate = new TransactionTemplate(transactions);
        this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.service = service;
    }

    @Override
    public void record(AuditEvent event) {
        AuditRecorded payload = new AuditRecorded(event.tenantId(), service,
                Objects.requireNonNullElse(event.actorType(), "SYSTEM"),
                Objects.requireNonNullElse(event.actorId(), service), event.action(),
                Objects.requireNonNullElse(event.resourceType(), ""),
                Objects.requireNonNullElse(event.resourceId(), ""), event.decision(), event.traceId(),
                event.attributes(), event.occurredAt());
        EventEnvelope<AuditRecorded> envelope = EventEnvelope.of(EVENT_TYPE, event.tenantId(), event.traceId(),
                payload, event.occurredAt());
        boolean writable = TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly();
        (writable ? joinOrCreate : separate).executeWithoutResult(status -> events.publish(Topics.AUDIT, envelope));
    }
}
