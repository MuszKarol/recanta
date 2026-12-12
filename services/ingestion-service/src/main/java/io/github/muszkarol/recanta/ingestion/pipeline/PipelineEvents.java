package io.github.muszkarol.recanta.ingestion.pipeline;

import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentExtractionFailed;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import java.time.Clock;
import java.util.Map;

/** Turns the pipeline's Kafka events into stages of the version they belong to. */
public class PipelineEvents {

    private final PipelineTracker tracker;
    private final PipelineStore store;
    private final Clock clock;

    public PipelineEvents(PipelineTracker tracker, PipelineStore store, Clock clock) {
        this.tracker = tracker;
        this.store = store;
        this.clock = clock;
    }

    public void uploaded(DocumentUploaded e) {
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(), new StageReached(Stage.UPLOADED,
                e.uploadedAt(), "v" + e.versionNumber() + ", " + e.contentType()));
    }

    public void extracted(DocumentExtracted e) {
        String detail = e.characters() + " characters" + (e.ocr() ? ", OCR" : "")
                + (e.pages() == null ? "" : ", " + e.pages() + " pages");
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(),
                new StageReached(Stage.EXTRACTED, e.extractedAt(), detail));
    }

    public void extractionFailed(DocumentExtractionFailed e) {
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(),
                new StageReached(Stage.FAILED, e.failedAt(), "Extraction: " + e.reason()));
    }

    public void cleaned(DocumentCleaned e) {
        String detail = "quality " + e.qualityScore()
                + (e.duplicateOf() == null ? "" : (e.exactDuplicate() ? ", copy of " : ", similar to ")
                        + e.duplicateOf());
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(),
                new StageReached(Stage.CLEANED, e.cleanedAt(), detail));
    }

    public void piiProcessed(DocumentPiiProcessed e) {
        int findings = e.findingsByType().values().stream().mapToInt(Integer::intValue).sum();
        String detail = findings + " findings, " + e.dataSubjects() + " data subjects"
                + (e.suspiciousInstructions() > 0 ? ", " + e.suspiciousInstructions() + " suspicious instructions" : "");
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(),
                new StageReached(Stage.PII_PROCESSED, e.processedAt(), detail));
    }

    public void reviewRequested(ReviewRequested e) {
        Map<String, String> d = e.details();
        if (e.kind() != ReviewKind.DOCUMENT_VERSION || !d.containsKey("versionId") || !d.containsKey("documentId")) {
            return;
        }
        store.linkReview(e.tenantId(), d.get("documentId"), d.get("versionId"), e.subjectId(), clock.instant());
        tracker.reached(e.tenantId(), d.get("documentId"), d.get("versionId"), new StageReached(Stage.IN_REVIEW,
                e.requestedAt(), e.requiredApprovals() + " approval(s) required"));
    }

    /**
     * Approval arrives as {@code document.approved}; only a rejection is taken from the review state. The review
     * request may still be in flight, so an unknown task is retried by the listener.
     */
    public void reviewStateChanged(ReviewStateChanged e) {
        if (e.kind() != ReviewKind.DOCUMENT_VERSION || e.status() != ReviewStatus.REJECTED) {
            return;
        }
        String versionId = store.versionOfReview(e.subjectId())
                .orElseThrow(() -> new IllegalStateException("Review " + e.subjectId() + " is not linked yet"));
        String documentId = store.find(e.tenantId(), versionId).map(PipelineRun::documentId).orElseThrow();
        tracker.reached(e.tenantId(), documentId, versionId, new StageReached(Stage.REJECTED, e.changedAt(),
                e.rejectedBy() == null ? null : "by " + e.rejectedBy()));
    }

    public void approved(DocumentApproved e) {
        String detail = e.automatic() ? "automatic rule" : "by " + e.approvedBy();
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(),
                new StageReached(Stage.APPROVED, e.approvedAt(), detail + ", level " + e.classification()));
    }

    public void indexed(VersionIndexed e) {
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(), new StageReached(Stage.INDEXED, e.indexedAt(),
                e.chunkIds().size() + " chunks, " + e.embeddingModel()));
    }

    public void published(VersionPublished e) {
        tracker.reached(e.tenantId(), e.documentId(), e.versionId(),
                new StageReached(Stage.PUBLISHED, e.publishedAt(), null));
    }
}
