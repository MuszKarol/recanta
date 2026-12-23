package com.recanta.recall.adapter.in.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.ReviewDecisionMade;
import com.recanta.recall.application.RecallService;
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
