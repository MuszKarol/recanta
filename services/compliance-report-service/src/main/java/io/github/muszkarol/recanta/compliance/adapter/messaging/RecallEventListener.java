package io.github.muszkarol.recanta.compliance.adapter.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.compliance.application.TimelineRecorder;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.NotificationRead;
import io.github.muszkarol.recanta.contracts.events.NotificationSent;
import io.github.muszkarol.recanta.contracts.events.RecallStateChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import java.util.function.BiConsumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class RecallEventListener {

    private static final String CONSUMER = "compliance-report-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final TimelineRecorder recorder;

    RecallEventListener(EventCodec codec, InboxDeduplicator inbox, TimelineRecorder recorder) {
        this.codec = codec;
        this.inbox = inbox;
        this.recorder = recorder;
    }

    @Transactional
    @KafkaListener(topics = Topics.RECALL_OPENED, groupId = CONSUMER)
    void onOpened(String message) {
        handle(message, RecallStateChanged.class, recorder::opened);
    }

    @Transactional
    @KafkaListener(topics = Topics.RECALL_APPROVED, groupId = CONSUMER)
    void onApproved(String message) {
        handle(message, RecallStateChanged.class, recorder::approved);
    }

    @Transactional
    @KafkaListener(topics = Topics.RECALL_CLOSED, groupId = CONSUMER)
    void onClosed(String message) {
        handle(message, RecallStateChanged.class, recorder::closed);
    }

    @Transactional
    @KafkaListener(topics = Topics.KNOWLEDGE_RECALLED, groupId = CONSUMER)
    void onContained(String message) {
        handle(message, KnowledgeRecalled.class, recorder::contained);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_ISSUED, groupId = CONSUMER)
    void onRevocationIssued(String message) {
        handle(message, RevocationIssued.class, recorder::revocationIssued);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_ACKED, groupId = CONSUMER)
    void onRevocationAcked(String message) {
        handle(message, RevocationAcked.class, recorder::revocationAcked);
    }

    @Transactional
    @KafkaListener(topics = Topics.NOTIFICATION_SENT, groupId = CONSUMER)
    void onNotificationSent(String message) {
        handle(message, NotificationSent.class, recorder::notificationSent);
    }

    @Transactional
    @KafkaListener(topics = Topics.NOTIFICATION_READ, groupId = CONSUMER)
    void onNotificationRead(String message) {
        handle(message, NotificationRead.class, recorder::notificationRead);
    }

    private <T> void handle(String message, Class<T> type, BiConsumer<String, T> target) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            target.accept(envelope.eventId(), envelope.payload());
        }
    }
}
