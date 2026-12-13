package io.github.muszkarol.recanta.ingestion.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentExtractionFailed;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineEvents;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Feeds every pipeline event into the version's workflow; its own consumer group reads each topic in full. */
@Component
@ConditionalOnProperty(name = "recanta.pipeline.temporal.enabled", havingValue = "true")
class PipelineListener {

    private static final String GROUP = "ingestion-pipeline";

    private final EventCodec codec;
    private final PipelineEvents pipeline;

    PipelineListener(EventCodec codec, PipelineEvents pipeline) {
        this.codec = codec;
        this.pipeline = pipeline;
    }

    @KafkaListener(topics = Topics.DOCUMENT_UPLOADED, groupId = GROUP)
    void onUploaded(String message) {
        pipeline.uploaded(codec.decode(message, DocumentUploaded.class).payload());
    }

    @KafkaListener(topics = Topics.DOCUMENT_EXTRACTED, groupId = GROUP)
    void onExtracted(String message) {
        pipeline.extracted(codec.decode(message, DocumentExtracted.class).payload());
    }

    @KafkaListener(topics = Topics.DOCUMENT_EXTRACTION_FAILED, groupId = GROUP)
    void onExtractionFailed(String message) {
        pipeline.extractionFailed(codec.decode(message, DocumentExtractionFailed.class).payload());
    }

    @KafkaListener(topics = Topics.DOCUMENT_CLEANED, groupId = GROUP)
    void onCleaned(String message) {
        pipeline.cleaned(codec.decode(message, DocumentCleaned.class).payload());
    }

    @KafkaListener(topics = Topics.DOCUMENT_PII_PROCESSED, groupId = GROUP)
    void onPiiProcessed(String message) {
        pipeline.piiProcessed(codec.decode(message, DocumentPiiProcessed.class).payload());
    }

    @KafkaListener(topics = Topics.REVIEW_REQUESTED, groupId = GROUP)
    void onReviewRequested(String message) {
        pipeline.reviewRequested(codec.decode(message, ReviewRequested.class).payload());
    }

    @KafkaListener(topics = Topics.REVIEW_STATE_CHANGED, groupId = GROUP)
    void onReviewStateChanged(String message) {
        pipeline.reviewStateChanged(codec.decode(message, ReviewStateChanged.class).payload());
    }

    @KafkaListener(topics = Topics.DOCUMENT_APPROVED, groupId = GROUP)
    void onApproved(String message) {
        pipeline.approved(codec.decode(message, DocumentApproved.class).payload());
    }

    @KafkaListener(topics = Topics.VERSION_INDEXED, groupId = GROUP)
    void onIndexed(String message) {
        pipeline.indexed(codec.decode(message, VersionIndexed.class).payload());
    }

    @KafkaListener(topics = Topics.VERSION_PUBLISHED, groupId = GROUP)
    void onPublished(String message) {
        pipeline.published(codec.decode(message, VersionPublished.class).payload());
    }
}
