package io.github.muszkarol.recanta.recall.adapter.in.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.recall.application.RecallService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class ReviewDecisionListener {

    private static final String CONSUMER = "recall-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final RecallService recalls;

    ReviewDecisionListener(EventCodec codec, InboxDeduplicator inbox, RecallService recalls) {
        this.codec = codec;
        this.inbox = inbox;
        this.recalls = recalls;
    }

    @Transactional
    @KafkaListener(topics = Topics.REVIEW_DECISION_MADE, groupId = CONSUMER)
    void onDecision(String message) {
        EventEnvelope<ReviewDecisionMade> envelope = codec.decode(message, ReviewDecisionMade.class);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            recalls.onDecision(envelope.payload());
        }
    }
}
