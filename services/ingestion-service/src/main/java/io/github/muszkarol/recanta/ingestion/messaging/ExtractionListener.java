package io.github.muszkarol.recanta.ingestion.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentExtractionFailed;
import io.github.muszkarol.recanta.ingestion.upload.ExtractionTracker;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class ExtractionListener {

    private static final String GROUP = "ingestion-service";

    private final EventCodec codec;
    private final ExtractionTracker tracker;

    ExtractionListener(EventCodec codec, ExtractionTracker tracker) {
        this.codec = codec;
        this.tracker = tracker;
    }

    @KafkaListener(topics = Topics.DOCUMENT_EXTRACTED, groupId = GROUP)
    void onExtracted(String message) {
        tracker.extracted(codec.decode(message, DocumentExtracted.class).payload());
    }

    @KafkaListener(topics = Topics.DOCUMENT_EXTRACTION_FAILED, groupId = GROUP)
    void onFailed(String message) {
        tracker.failed(codec.decode(message, DocumentExtractionFailed.class).payload());
    }
}
