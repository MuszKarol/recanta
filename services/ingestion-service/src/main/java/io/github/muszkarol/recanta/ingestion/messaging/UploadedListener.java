package io.github.muszkarol.recanta.ingestion.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.ingestion.extraction.ExtractionService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Extraction runs asynchronously from the upload request; the status check in the service makes it idempotent. */
@Component
class UploadedListener {

    private final EventCodec codec;
    private final ExtractionService extraction;

    UploadedListener(EventCodec codec, ExtractionService extraction) {
        this.codec = codec;
        this.extraction = extraction;
    }

    @KafkaListener(topics = Topics.DOCUMENT_UPLOADED, groupId = "ingestion-extraction")
    void onUploaded(String message) {
        EventEnvelope<DocumentUploaded> envelope = codec.decode(message, DocumentUploaded.class);
        extraction.extract(envelope.payload());
    }
}
