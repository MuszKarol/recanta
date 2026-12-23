package com.recanta.grants.adapter.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.AgentChanged;
import com.recanta.contracts.events.ReviewDecisionMade;
import com.recanta.contracts.events.RevocationAcked;
import com.recanta.contracts.events.RevocationOverdue;
import com.recanta.grants.application.GrantAutomation;
import com.recanta.grants.application.GrantReviewDecisions;
import java.util.function.Consumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class GrantEventListener {

    private static final String CONSUMER = "grant-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final GrantAutomation automation;
    private final GrantReviewDecisions reviewDecisions;

    GrantEventListener(EventCodec codec, InboxDeduplicator inbox, GrantAutomation automation,
            GrantReviewDecisions reviewDecisions) {
        this.codec = codec;
        this.inbox = inbox;
        this.automation = automation;
        this.reviewDecisions = reviewDecisions;
    }

    @Transactional
    @KafkaListener(topics = Topics.REVIEW_DECISION_MADE, groupId = CONSUMER)
    void onReviewDecision(String message) {
        handle(message, ReviewDecisionMade.class, reviewDecisions::onDecision);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_OVERDUE, groupId = CONSUMER)
    void onRevocationOverdue(String message) {
        handle(message, RevocationOverdue.class, automation::onRevocationOverdue);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_ACKED, groupId = CONSUMER)
    void onRevocationAcked(String message) {
        handle(message, RevocationAcked.class, automation::onRevocationAcked);
    }

    @Transactional
    @KafkaListener(topics = Topics.AGENT_CHANGED, groupId = CONSUMER)
    void onAgentChanged(String message) {
        handle(message, AgentChanged.class, automation::onAgentChanged);
    }

    private <T> void handle(String message, Class<T> type, Consumer<T> action) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            action.accept(envelope.payload());
        }
    }
}
