package com.recanta.notifications.adapter.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.NotificationRequested;
import com.recanta.notifications.application.RequestIntake;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class RequestListener {

    private static final String CONSUMER = "notification-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final RequestIntake intake;

    RequestListener(EventCodec codec, InboxDeduplicator inbox, RequestIntake intake) {
        this.codec = codec;
        this.inbox = inbox;
        this.intake = intake;
    }

    @Transactional
    @KafkaListener(topics = Topics.NOTIFICATION_REQUESTED, groupId = CONSUMER)
    void onRequested(String message) {
        EventEnvelope<NotificationRequested> envelope = codec.decode(message, NotificationRequested.class);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            intake.on(envelope.payload());
        }
    }
}
