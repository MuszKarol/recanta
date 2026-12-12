package io.github.muszkarol.recanta.ingestion.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PipelineEventsTest {

    private static final Instant T0 = Instant.parse("2026-12-12T08:00:00Z");

    record Reached(String documentId, String versionId, StageReached event) {}

    private final List<Reached> reached = new ArrayList<>();
    private final InMemoryPipelineStore store = new InMemoryPipelineStore();
    private final PipelineEvents events = new PipelineEvents(
            (tenant, doc, version, event) -> reached.add(new Reached(doc, version, event)), store,
            Clock.fixed(T0, ZoneOffset.UTC));

    @Test
    void describesEachStepBriefly() {
        events.cleaned(new DocumentCleaned("acme", "spc_1", "doc_1", "ver_2", "s3://c/k", "pl", 900, 87, List.of(),
                "ver_1", true, T0));
        events.piiProcessed(new DocumentPiiProcessed("acme", "doc_1", "ver_2", "s3://a/k",
                Map.of("PERSON", 2, "PESEL", 1), 2, 1, T0));
        events.approved(new DocumentApproved("acme", "spc_1", "doc_1", "ver_2", null, true, T0, 1, "s3://a/k", "t"));
        events.indexed(new VersionIndexed("acme", "spc_1", "doc_1", "ver_2", List.of("c1", "c2"), "bge-m3", T0,
                Map.of()));

        assertThat(reached).extracting(r -> r.event().stage() + ": " + r.event().detail()).containsExactly(
                "CLEANED: quality 87, copy of ver_1",
                "PII_PROCESSED: 3 findings, 2 data subjects, 1 suspicious instructions",
                "APPROVED: automatic rule, level 1",
                "INDEXED: 2 chunks, bge-m3");
    }

    @Test
    void linksTheReviewTaskSoARejectionFindsItsVersion() {
        events.reviewRequested(review(ReviewKind.DOCUMENT_VERSION, Map.of("documentId", "doc_1", "versionId",
                "ver_3")));
        events.reviewStateChanged(new ReviewStateChanged("acme", ReviewKind.DOCUMENT_VERSION, "rvt_1",
                ReviewStatus.REJECTED, List.of(), "anna", null, null, T0));

        assertThat(reached).extracting(r -> r.event().stage()).containsExactly(Stage.IN_REVIEW, Stage.REJECTED);
        assertThat(reached.getLast().versionId()).isEqualTo("ver_3");
        assertThat(reached.getLast().event().detail()).isEqualTo("by anna");
    }

    @Test
    void ignoresOtherReviewsAndRetriesARejectionThatArrivesFirst() {
        events.reviewRequested(review(ReviewKind.GRANT, Map.of()));
        events.reviewStateChanged(new ReviewStateChanged("acme", ReviewKind.DOCUMENT_VERSION, "rvt_1",
                ReviewStatus.APPROVED, List.of("anna"), null, null, null, T0));

        assertThat(reached).isEmpty();
        assertThatThrownBy(() -> events.reviewStateChanged(new ReviewStateChanged("acme",
                ReviewKind.DOCUMENT_VERSION, "rvt_9", ReviewStatus.REJECTED, List.of(), "anna", null, null, T0)))
                .hasMessageContaining("not linked yet");
    }

    private static ReviewRequested review(ReviewKind kind, Map<String, String> details) {
        return new ReviewRequested("acme", kind, "rvt_1", "Handbook v3", List.of("spc_1"), "edward", 1, List.of(),
                details, T0, null);
    }
}
