package io.github.muszkarol.recanta.extraction.extract;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.AnswerReingested;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentExtractionFailed;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns a stored raw file into the TEXT artifact and emits {@code document.extracted}, plus
 * {@code answer.reingested} for every answer receipt in the text. A file that cannot be read emits
 * {@code document.extraction_failed}; storage and broker errors propagate so the event is retried.
 */
public class ExtractionService {

    private static final Logger LOG = LoggerFactory.getLogger(ExtractionService.class);

    private final ExtractionStore extractions;
    private final ObjectStorage storage;
    private final TextExtractor extractor;
    private final ReceiptScanner receipts;
    private final DomainEventPublisher events;
    private final String textBucket;
    private final Clock clock;

    public ExtractionService(ExtractionStore extractions, ObjectStorage storage, TextExtractor extractor,
            ReceiptScanner receipts, DomainEventPublisher events, String textBucket, Clock clock) {
        this.extractions = extractions;
        this.storage = storage;
        this.extractor = extractor;
        this.receipts = receipts;
        this.events = events;
        this.textBucket = textBucket;
        this.clock = clock;
    }

    @Transactional
    public void extract(DocumentUploaded event) {
        if (extractions.find(event.tenantId(), event.versionId()).isPresent()) {
            return;
        }
        byte[] raw = storage.get(URI.create(event.rawObjectUri()));
        TextExtractor.Extracted result;
        try {
            result = extractor.extract(raw);
        } catch (ExtractionFailedException e) {
            fail(event, e);
            return;
        }
        if (result.truncated()) {
            LOG.warn("Text of {} truncated at {} characters", event.versionId(), result.text().length());
        }
        Instant now = clock.instant();
        String key = event.tenantId() + "/" + event.documentId() + "/" + event.versionId() + ".txt";
        URI text = storage.put(textBucket, key, result.text().getBytes(StandardCharsets.UTF_8),
                "text/plain; charset=utf-8");
        extractions.save(new Extraction(event.tenantId(), event.versionId(), event.documentId(), event.spaceId(),
                Extraction.Status.EXTRACTED, text, result.language(), result.text().length(), result.ocr(),
                result.pages(), result.tables(), null, now));
        var payload = new DocumentExtracted(event.tenantId(), event.spaceId(), event.documentId(), event.versionId(),
                text.toString(), result.language(), result.text().length(), now, result.ocr(), result.pages(),
                result.tables(), result.metadata());
        events.publish(Topics.DOCUMENT_EXTRACTED,
                EventEnvelope.of("document.extracted", event.tenantId(), null, payload, now));
        for (String answerId : receipts.answerIds(result.text(), event.tenantId())) {
            var reingested = new AnswerReingested(event.tenantId(), answerId, event.spaceId(), event.documentId(),
                    event.versionId(), now);
            events.publish(Topics.ANSWER_REINGESTED,
                    EventEnvelope.of("answer.reingested", event.tenantId(), null, reingested, now));
        }
    }

    private void fail(DocumentUploaded event, ExtractionFailedException e) {
        LOG.warn("Extraction of {} failed: {} ({})", event.versionId(), e.reason(), e.getMessage());
        Instant now = clock.instant();
        extractions.save(new Extraction(event.tenantId(), event.versionId(), event.documentId(), event.spaceId(),
                Extraction.Status.FAILED, null, null, 0, false, null, 0, e.reason(), now));
        var payload = new DocumentExtractionFailed(event.tenantId(), event.spaceId(), event.documentId(),
                event.versionId(), e.reason().name(), now);
        events.publish(Topics.DOCUMENT_EXTRACTION_FAILED,
                EventEnvelope.of("document.extraction_failed", event.tenantId(), null, payload, now));
    }
}
