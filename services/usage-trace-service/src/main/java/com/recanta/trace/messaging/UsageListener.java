package com.recanta.trace.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.KnowledgeUsageEvent;
import com.recanta.trace.chain.UsageIngestService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class UsageListener {

    private static final String CONSUMER = "usage-trace-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final UsageIngestService ingest;

    UsageListener(EventCodec codec, InboxDeduplicator inbox, UsageIngestService ingest) {
        this.codec = codec;
        this.inbox = inbox;
        this.ingest = ingest;
    }

    @Transactional
    @KafkaListener(topics = Topics.KNOWLEDGE_USAGE, groupId = CONSUMER)
    void onUsage(String message) {
        EventEnvelope<KnowledgeUsageEvent> envelope = codec.decode(message, KnowledgeUsageEvent.class);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            ingest.ingest(envelope.payload());
        }
    }
}
