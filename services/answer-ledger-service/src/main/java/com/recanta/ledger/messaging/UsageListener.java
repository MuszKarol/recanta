package com.recanta.ledger.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.KnowledgeUsageEvent;
import com.recanta.ledger.retrieval.RetrievalProjection;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class UsageListener {

    private static final String CONSUMER = "answer-ledger-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final RetrievalProjection retrievals;

    UsageListener(EventCodec codec, InboxDeduplicator inbox, RetrievalProjection retrievals) {
        this.codec = codec;
        this.inbox = inbox;
        this.retrievals = retrievals;
    }

    @Transactional
    @KafkaListener(topics = Topics.KNOWLEDGE_USAGE, groupId = CONSUMER)
    void onUsage(String message) {
        EventEnvelope<KnowledgeUsageEvent> envelope = codec.decode(message, KnowledgeUsageEvent.class);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            retrievals.onUsage(envelope.payload());
        }
    }
}
