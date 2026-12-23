package com.recanta.privacy.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.Topics;
import com.recanta.contracts.events.DocumentCleaned;
import com.recanta.privacy.processing.PiiProcessingService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class CleanedListener {

    private final EventCodec codec;
    private final PiiProcessingService processing;

    CleanedListener(EventCodec codec, PiiProcessingService processing) {
        this.codec = codec;
        this.processing = processing;
    }

    @KafkaListener(topics = Topics.DOCUMENT_CLEANED, groupId = "privacy-service")
    void onCleaned(String message) {
        processing.process(codec.decode(message, DocumentCleaned.class).payload());
    }
}
