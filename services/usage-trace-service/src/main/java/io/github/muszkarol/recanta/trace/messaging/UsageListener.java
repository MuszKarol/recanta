package io.github.muszkarol.recanta.trace.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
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
