package io.github.muszkarol.recanta.reviews.adapter.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.reviews.application.ReviewProjection;
import java.util.function.Consumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class ReviewEventListener {

    private static final String CONSUMER = "review-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final ReviewProjection projection;

    ReviewEventListener(EventCodec codec, InboxDeduplicator inbox, ReviewProjection projection) {
        this.codec = codec;
        this.inbox = inbox;
        this.projection = projection;
    }

    @Transactional
    @KafkaListener(topics = Topics.REVIEW_REQUESTED, groupId = CONSUMER)
    void onRequested(String message) {
        handle(message, ReviewRequested.class, projection::onRequested);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVIEW_STATE_CHANGED, groupId = CONSUMER)
    void onStateChanged(String message) {
        handle(message, ReviewStateChanged.class, projection::onStateChanged);
    }

    private <T> void handle(String message, Class<T> type, Consumer<T> action) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            action.accept(envelope.payload());
        }
    }
}
