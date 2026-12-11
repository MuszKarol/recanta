package io.github.muszkarol.recanta.ingestion.upload;

import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentExtractionFailed;
import java.net.URI;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Mirrors the outcome reported by extraction-service onto the upload, so uploaders see failures. */
@Component
public class ExtractionTracker {

    private final UploadStore uploads;

    public ExtractionTracker(UploadStore uploads) {
        this.uploads = uploads;
    }

    @Transactional
    public void extracted(DocumentExtracted e) {
        uploads.find(e.tenantId(), e.versionId())
                .filter(u -> u.status() == UploadStatus.STORED)
                .ifPresent(u -> uploads.save(u.extracted(URI.create(e.textObjectUri()), e.language())));
    }

    @Transactional
    public void failed(DocumentExtractionFailed e) {
        uploads.find(e.tenantId(), e.versionId())
                .filter(u -> u.status() == UploadStatus.STORED)
                .ifPresent(u -> uploads.save(u.failed(e.reason())));
    }
}
