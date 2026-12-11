package io.github.muszkarol.recanta.ingestion.extraction;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.AnswerReingested;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.ingestion.IngestionProperties;
import io.github.muszkarol.recanta.ingestion.upload.Upload;
import io.github.muszkarol.recanta.ingestion.upload.UploadStatus;
import io.github.muszkarol.recanta.ingestion.upload.UploadStore;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns a stored raw file into plain text and emits {@code document.extracted}, plus {@code answer.reingested}
 * for every answer receipt found in the text.
 */
public class ExtractionService {

    private static final Logger LOG = LoggerFactory.getLogger(ExtractionService.class);

    private final UploadStore uploads;
    private final ObjectStorage storage;
    private final TextExtractor extractor;
    private final ReceiptScanner receipts;
    private final DomainEventPublisher events;
    private final IngestionProperties props;
    private final Clock clock;

    public ExtractionService(UploadStore uploads, ObjectStorage storage, TextExtractor extractor,
            ReceiptScanner receipts, DomainEventPublisher events, IngestionProperties props, Clock clock) {
        this.uploads = uploads;
        this.storage = storage;
        this.extractor = extractor;
        this.receipts = receipts;
        this.events = events;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public void extract(DocumentUploaded event) {
        Upload upload = uploads.find(event.tenantId(), event.versionId()).orElseThrow(
                () -> new IllegalArgumentException("Unknown upload " + event.versionId()));
        if (upload.status() != UploadStatus.STORED) {
            return;
        }
        TextExtractor.Extracted result;
        try {
            result = extractor.extract(storage.get(upload.rawUri()));
        } catch (ExtractionFailedException e) {
            LOG.warn("Extraction failed for {}: {}", upload.versionId(), e.getMessage());
            uploads.save(upload.failed(e.getMessage()));
            return;
        }
        if (result.truncated()) {
            LOG.warn("Text of {} truncated at {} characters", upload.versionId(), props.maxTextCharacters());
        }
        Instant now = clock.instant();
        String key = upload.tenantId() + "/" + upload.documentId() + "/" + upload.versionId() + ".txt";
        URI text = storage.put(props.textBucket(), key, result.text().getBytes(StandardCharsets.UTF_8),
                "text/plain; charset=utf-8");
        uploads.save(upload.extracted(text, result.language()));
        var payload = new DocumentExtracted(upload.tenantId(), upload.spaceId(), upload.documentId(),
                upload.versionId(), text.toString(), result.language(), result.text().length(), now,
                false, null, 0, Map.of());
        events.publish(Topics.DOCUMENT_EXTRACTED,
                EventEnvelope.of("document.extracted", upload.tenantId(), null, payload, now));
        for (String answerId : receipts.answerIds(result.text(), upload.tenantId())) {
            var reingested = new AnswerReingested(upload.tenantId(), answerId, upload.spaceId(), upload.documentId(),
                    upload.versionId(), now);
            events.publish(Topics.ANSWER_REINGESTED,
                    EventEnvelope.of("answer.reingested", upload.tenantId(), null, reingested, now));
        }
    }
}
