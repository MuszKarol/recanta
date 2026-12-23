package com.recanta.recall.adapter.in.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.NotificationFailed;
import com.recanta.contracts.events.NotificationRead;
import com.recanta.contracts.events.NotificationSent;
import com.recanta.recall.application.NotificationOutcomes;
import java.util.function.Consumer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "recanta.recall.notifications.delivery", havingValue = "service")
class NotificationListener {

    private static final String CONSUMER = "recall-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final NotificationOutcomes outcomes;

    NotificationListener(EventCodec codec, InboxDeduplicator inbox, NotificationOutcomes outcomes) {
        this.codec = codec;
        this.inbox = inbox;
        this.outcomes = outcomes;
    }

    @Transactional
    @KafkaListener(topics = Topics.NOTIFICATION_SENT, groupId = CONSUMER)
    void onSent(String message) {
        handle(message, NotificationSent.class, outcomes::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.NOTIFICATION_FAILED, groupId = CONSUMER)
    void onFailed(String message) {
        handle(message, NotificationFailed.class, outcomes::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.NOTIFICATION_READ, groupId = CONSUMER)
    void onRead(String message) {
        handle(message, NotificationRead.class, outcomes::on);
    }

    private <T> void handle(String message, Class<T> type, Consumer<T> action) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            action.accept(envelope.payload());
        }
    }
}
