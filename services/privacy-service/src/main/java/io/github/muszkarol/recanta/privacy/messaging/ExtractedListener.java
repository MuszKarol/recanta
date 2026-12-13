package io.github.muszkarol.recanta.privacy.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.privacy.processing.PiiProcessingService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class ExtractedListener {

    private final EventCodec codec;
    private final PiiProcessingService processing;

    ExtractedListener(EventCodec codec, PiiProcessingService processing) {
        this.codec = codec;
        this.processing = processing;
    }

    @KafkaListener(topics = Topics.DOCUMENT_EXTRACTED, groupId = "privacy-service")
    void onExtracted(String message) {
        processing.process(codec.decode(message, DocumentExtracted.class).payload());
    }
}
