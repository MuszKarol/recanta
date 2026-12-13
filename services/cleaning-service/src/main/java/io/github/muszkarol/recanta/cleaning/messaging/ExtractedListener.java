package io.github.muszkarol.recanta.cleaning.messaging;

import io.github.muszkarol.recanta.cleaning.clean.CleaningService;
import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Redeliveries are absorbed by the stored outcome of each version. */
@Component
class ExtractedListener {

    private final EventCodec codec;
    private final CleaningService cleaning;

    ExtractedListener(EventCodec codec, CleaningService cleaning) {
        this.codec = codec;
        this.cleaning = cleaning;
    }

    @KafkaListener(topics = Topics.DOCUMENT_EXTRACTED, groupId = "cleaning-service")
    void onExtracted(String message) {
        cleaning.clean(codec.decode(message, DocumentExtracted.class).payload());
    }
}
