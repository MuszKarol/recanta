package com.recanta.extraction.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.Topics;
import com.recanta.contracts.events.DocumentUploaded;
import com.recanta.extraction.extract.ExtractionService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Redeliveries are absorbed by the stored outcome of each version. */
@Component
class UploadedListener {

    private final EventCodec codec;
    private final ExtractionService extraction;

    UploadedListener(EventCodec codec, ExtractionService extraction) {
        this.codec = codec;
        this.extraction = extraction;
    }

    @KafkaListener(topics = Topics.DOCUMENT_UPLOADED, groupId = "extraction-service")
    void onUploaded(String message) {
        extraction.extract(codec.decode(message, DocumentUploaded.class).payload());
    }
}
