package com.recanta.catalog.adapter.in.messaging;

import com.recanta.catalog.application.CatalogService;
import com.recanta.catalog.application.CurationPipelineService;
import com.recanta.catalog.application.RecallContainmentService;
import com.recanta.catalog.application.ReviewService;
import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.DocumentCleaned;
import com.recanta.contracts.events.DocumentExtracted;
import com.recanta.contracts.events.DocumentPiiProcessed;
import com.recanta.contracts.events.DocumentScreened;
import com.recanta.contracts.events.DocumentUploaded;
import com.recanta.contracts.events.KnowledgeRecalled;
import com.recanta.contracts.events.ReviewDecisionMade;
import com.recanta.contracts.events.VersionIndexed;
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
