package com.recanta.audit.messaging;

import com.recanta.audit.log.AuditEntry;
import com.recanta.audit.log.AuditLog;
import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.AuditRecorded;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class AuditListener {

    private static final String CONSUMER = "audit-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final AuditLog log;

    AuditListener(EventCodec codec, InboxDeduplicator inbox, AuditLog log) {
        this.codec = codec;
        this.inbox = inbox;
        this.log = log;
    }

    @Transactional
    @KafkaListener(topics = Topics.AUDIT, groupId = CONSUMER)
    void onAudit(String message) {
        EventEnvelope<AuditRecorded> envelope = codec.decode(message, AuditRecorded.class);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            log.append(entry(envelope.eventId(), envelope.payload()));
        }
    }

    static AuditEntry entry(String eventId, AuditRecorded a) {
        return new AuditEntry(a.tenantId(), eventId, a.occurredAt(), a.service(), a.actorType(), a.actorId(),
                a.action(), a.resourceType(), a.resourceId(), a.decision(), a.traceId(), a.attributes());
    }
}
