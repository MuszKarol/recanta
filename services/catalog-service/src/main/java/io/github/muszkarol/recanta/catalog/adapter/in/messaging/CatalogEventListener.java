package io.github.muszkarol.recanta.catalog.adapter.in.messaging;

import io.github.muszkarol.recanta.catalog.application.CatalogService;
import io.github.muszkarol.recanta.catalog.application.CurationPipelineService;
import io.github.muszkarol.recanta.catalog.application.RecallContainmentService;
import io.github.muszkarol.recanta.catalog.application.ReviewService;
import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentScreened;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import java.util.function.Consumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class CatalogEventListener {

    private static final String CONSUMER = "catalog-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final CurationPipelineService pipeline;
    private final CatalogService catalog;
    private final RecallContainmentService containment;
    private final ReviewService reviews;

    CatalogEventListener(EventCodec codec, InboxDeduplicator inbox, CurationPipelineService pipeline,
            CatalogService catalog, RecallContainmentService containment, ReviewService reviews) {
        this.codec = codec;
        this.inbox = inbox;
        this.pipeline = pipeline;
        this.catalog = catalog;
        this.containment = containment;
        this.reviews = reviews;
    }

    @Transactional
    @KafkaListener(topics = Topics.REVIEW_DECISION_MADE, groupId = CONSUMER)
    void onReviewDecision(String message) {
        handle(message, ReviewDecisionMade.class, reviews::onDecision);
    }

    @Transactional
    @KafkaListener(topics = Topics.DOCUMENT_UPLOADED, groupId = CONSUMER)
    void onUploaded(String message) {
        handle(message, DocumentUploaded.class, pipeline::onUploaded);
    }

    @Transactional
    @KafkaListener(topics = Topics.DOCUMENT_EXTRACTED, groupId = CONSUMER)
    void onExtracted(String message) {
        handle(message, DocumentExtracted.class, pipeline::onExtracted);
    }

    @Transactional
    @KafkaListener(topics = Topics.DOCUMENT_CLEANED, groupId = CONSUMER)
    void onCleaned(String message) {
        handle(message, DocumentCleaned.class, pipeline::onCleaned);
    }

    @Transactional
    @KafkaListener(topics = Topics.DOCUMENT_PII_PROCESSED, groupId = CONSUMER)
    void onPiiProcessed(String message) {
        handle(message, DocumentPiiProcessed.class, pipeline::onPiiProcessed);
    }

    @Transactional
    @KafkaListener(topics = Topics.DOCUMENT_SCREENED, groupId = CONSUMER)
    void onScreened(String message) {
        handle(message, DocumentScreened.class, pipeline::onScreened);
    }

    @Transactional
    @KafkaListener(topics = Topics.VERSION_INDEXED, groupId = CONSUMER)
    void onIndexed(String message) {
        handle(message, VersionIndexed.class, e -> catalog.publishIndexed(e.tenantId(), e.versionId()));
    }

    @Transactional
    @KafkaListener(topics = Topics.KNOWLEDGE_RECALLED, groupId = CONSUMER)
    void onRecalled(String message) {
        handle(message, KnowledgeRecalled.class, containment::apply);
    }

    private <T> void handle(String message, Class<T> type, Consumer<T> handler) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            handler.accept(envelope.payload());
        }
    }
}
