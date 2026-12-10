package io.github.muszkarol.recanta.compliance.application;

import static io.github.muszkarol.recanta.compliance.application.ComplianceFixtures.OPENED;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.TimelineKind;
import io.github.muszkarol.recanta.contracts.events.RecallStateChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.util.List;
import org.junit.jupiter.api.Test;

class TimelineRecorderTest {

    final ComplianceFixtures f = new ComplianceFixtures();

    static RecallStateChanged opened(String recallId, RecallType type) {
        return new RecallStateChanged("acme", recallId, type, Severity.HIGH, "OPENED", "stefan", "Wrong data",
                OPENED);
    }

    @Test
    void opensAPendingReportForLeaksOnly() {
        f.recorder.opened("evt_1", opened("rcl_1", RecallType.LEAK));
        f.recorder.opened("evt_1", opened("rcl_1", RecallType.LEAK));
        f.recorder.opened("evt_2", opened("rcl_2", RecallType.ERROR));

        assertThat(f.store.reports.values()).singleElement().satisfies(r -> {
            assertThat(r.recallId()).isEqualTo("rcl_1");
            assertThat(r.status()).isEqualTo(ReportStatus.PENDING);
            assertThat(r.nextAttemptAt()).isEqualTo(OPENED);
        });
        assertThat(f.store.timeline(("acme"), "rcl_1")).singleElement()
                .satisfies(e -> assertThat(e.details()).containsEntry("reason", "Wrong data"));
    }

    @Test
    void linksAcknowledgementsToTheRecallThroughTheirRevocation() {
        f.recorder.revocationIssued("evt_1", new RevocationIssued("acme", "rev_1", "rcl_1", "agt_a", RecallType.LEAK,
                Severity.HIGH, "doc_1", List.of("ver_1"), List.of("chk_1", "chk_2"), null, OPENED,
                OPENED.plusSeconds(3600)));
        f.recorder.revocationAcked("evt_2", new RevocationAcked("acme", "rev_1", "agt_a", 2, OPENED.plusSeconds(60)));
        f.recorder.revocationAcked("evt_3", new RevocationAcked("acme", "rev_9", "agt_b", 1, OPENED.plusSeconds(60)));

        assertThat(f.store.timeline("acme", "rcl_1")).extracting(e -> e.kind())
                .containsExactly(TimelineKind.REVOCATION_ISSUED, TimelineKind.REVOCATION_ACKED);
        assertThat(f.store.timeline.get("evt_2").recallId()).isEqualTo("rcl_1");
        assertThat(f.store.timeline.get("evt_3").recallId()).isNull();
    }
}
