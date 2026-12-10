package io.github.muszkarol.recanta.lineage.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.AnswerReingested;
import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import io.github.muszkarol.recanta.lineage.graph.GraphProjector;
import java.util.function.Consumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class LineageListener {

    private static final String CONSUMER = "lineage-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final GraphProjector projector;

    LineageListener(EventCodec codec, InboxDeduplicator inbox, GraphProjector projector) {
        this.codec = codec;
        this.inbox = inbox;
        this.projector = projector;
    }

    @Transactional
    @KafkaListener(topics = Topics.VERSION_INDEXED, groupId = CONSUMER)
    void onVersionIndexed(String message) {
        handle(message, VersionIndexed.class, projector::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.DOCUMENT_PII_PROCESSED, groupId = CONSUMER)
    void onPiiProcessed(String message) {
        handle(message, DocumentPiiProcessed.class, projector::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.KNOWLEDGE_USAGE, groupId = CONSUMER)
    void onUsage(String message) {
        handle(message, KnowledgeUsageEvent.class, projector::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.ANSWER_REPORTED, groupId = CONSUMER)
    void onAnswer(String message) {
        handle(message, AnswerReported.class, projector::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.ANSWER_REINGESTED, groupId = CONSUMER)
    void onReingested(String message) {
        handle(message, AnswerReingested.class, projector::on);
    }

    private <T> void handle(String message, Class<T> type, Consumer<T> action) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            action.accept(envelope.payload());
        }
    }
}
