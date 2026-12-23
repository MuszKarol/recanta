package io.github.muszkarol.recanta.ingestion.upload;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentExtractionFailed;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExtractionTrackerTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    private final InMemoryUploadStore store = new InMemoryUploadStore();
    private final ExtractionTracker tracker = new ExtractionTracker(store);

    private void stored(String versionId) {
        store.save(new Upload(versionId, "acme", "spc_1", "doc_1", 1, "Zwroty", "a.pdf", "application/pdf", 10,
                "a".repeat(64), URI.create("s3://recanta-raw/acme/doc_1/" + versionId), null, null,
                UploadStatus.STORED, null, "editor-1", T0));
    }

    @Test
    void marksUploadExtracted() {
        stored("ver_1");

        tracker.extracted(new DocumentExtracted("acme", "spc_1", "doc_1", "ver_1", "s3://recanta-text/acme/doc_1/ver_1.txt",
                "pl", 120, T0, true, 2, 0, Map.of()));

        Upload upload = store.uploads.get("ver_1");
        assertThat(upload.status()).isEqualTo(UploadStatus.EXTRACTED);
        assertThat(upload.textUri()).hasToString("s3://recanta-text/acme/doc_1/ver_1.txt");
        assertThat(upload.language()).isEqualTo("pl");
    }

    @Test
    void marksUploadFailedOnlyWhileStored() {
        stored("ver_1");
        var failure = new DocumentExtractionFailed("acme", "spc_1", "doc_1", "ver_1", "NO_TEXT", T0);

        tracker.failed(failure);
        tracker.extracted(new DocumentExtracted("acme", "spc_1", "doc_1", "ver_1", "s3://recanta-text/x", null, 1, T0,
                false, null, 0, Map.of()));

        Upload upload = store.uploads.get("ver_1");
        assertThat(upload.status()).isEqualTo(UploadStatus.FAILED);
        assertThat(upload.error()).isEqualTo("NO_TEXT");
    }

    @Test
    void ignoresOtherTenants() {
        stored("ver_1");

        tracker.failed(new DocumentExtractionFailed("globex", "spc_1", "doc_1", "ver_1", "NO_TEXT", T0));

        assertThat(store.uploads.get("ver_1").status()).isEqualTo(UploadStatus.STORED);
    }
}
