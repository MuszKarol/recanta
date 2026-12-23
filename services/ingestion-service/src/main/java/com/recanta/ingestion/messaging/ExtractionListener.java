package com.recanta.ingestion.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.Topics;
import com.recanta.contracts.events.DocumentExtracted;
import com.recanta.contracts.events.DocumentExtractionFailed;
import com.recanta.ingestion.upload.ExtractionTracker;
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
