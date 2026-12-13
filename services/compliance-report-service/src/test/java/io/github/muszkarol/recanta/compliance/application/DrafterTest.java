package io.github.muszkarol.recanta.compliance.application;

import static io.github.muszkarol.recanta.compliance.application.ComplianceFixtures.AWARE;
import static io.github.muszkarol.recanta.compliance.application.ComplianceFixtures.OPENED;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.contracts.events.BreachReportDrafted;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

class DrafterTest {

    final ComplianceFixtures f = new ComplianceFixtures();

    @Test
    void draftsOnceTheReachShowsPersonalData() {
        BreachReport report = f.drafted();

        assertThat(report.status()).isEqualTo(ReportStatus.DRAFT);
        assertThat(report.version()).isEqualTo(1);
        assertThat(report.deadline()).isEqualTo(AWARE.plus(Duration.ofHours(72)));
        ReportVersion v1 = f.store.version("brp_1", 1).orElseThrow();
        assertThat(v1.assessment()).isNull();
        assertThat(v1.hash()).hasSize(64);
        assertThat(v1.facts().dataSubjects()).isEqualTo(2);
        assertThat(v1.facts().records()).isEqualTo(16);
        assertThat(v1.facts().dpoContact()).isEqualTo("dpo@acme.test");
        assertThat(f.published).singleElement().satisfies(e -> {
            assertThat(e.type()).isEqualTo("breach.report.drafted");
            assertThat(((BreachReportDrafted) e.payload()).deadline()).isEqualTo(Instant.parse("2026-12-04T08:00:00Z"));
        });
        assertThat(f.audit).extracting(a -> a.action()).containsExactly("breach.report.drafted");
    }

    @Test
    void waitsWithBackoffUntilTheReachIsComputed() {
        f.leakRecall("rcl_1", null);
        f.store.createIfAbsent(BreachReport.pending("brp_1", "acme", "rcl_1", OPENED));

        assertThat(f.drafter.draftDue()).isEqualTo(1);
        assertThat(f.drafter.draftDue()).isZero();
        BreachReport waiting = f.store.reports.get("brp_1");
        assertThat(waiting.status()).isEqualTo(ReportStatus.PENDING);
        assertThat(waiting.note()).isEqualTo("Reach not computed yet");
        assertThat(waiting.nextAttemptAt()).isEqualTo(OPENED.plusSeconds(30));

        f.clock.advance(Duration.ofSeconds(30));
        f.drafter.draftDue();
        assertThat(f.store.reports.get("brp_1").nextAttemptAt()).isEqualTo(f.clock.now.plusSeconds(60));

        f.leakRecall("rcl_1", "imp_1");
        f.impact("imp_1", 1, List.of());
        f.clock.advance(Duration.ofMinutes(1));
        f.drafter.draftDue();
        assertThat(f.store.reports.get("brp_1").status()).isEqualTo(ReportStatus.DRAFT);
    }

    @Test
    void keepsTryingWhenRecallServiceIsDown() {
        f.leakRecall("rcl_1", "imp_1");
        f.recalls.failure = new ResourceAccessException("Connection refused");
        f.store.createIfAbsent(BreachReport.pending("brp_1", "acme", "rcl_1", OPENED));

        f.drafter.draftDue();

        BreachReport waiting = f.store.reports.get("brp_1");
        assertThat(waiting.status()).isEqualTo(ReportStatus.PENDING);
        assertThat(waiting.note()).contains("ResourceAccessException");
        assertThat(f.published).isEmpty();
    }

    @Test
    void closesReportsWhoseReachHoldsNoPersonalData() {
        f.leakRecall("rcl_1", "imp_1");
        f.impact("imp_1", 0, List.of());
        f.store.createIfAbsent(BreachReport.pending("brp_1", "acme", "rcl_1", OPENED));

        f.drafter.draftDue();

        assertThat(f.store.reports.get("brp_1").status()).isEqualTo(ReportStatus.NOT_APPLICABLE);
        assertThat(f.published).isEmpty();
        assertThat(f.audit).singleElement().satisfies(a -> {
            assertThat(a.action()).isEqualTo("breach.report.not_applicable");
            assertThat(a.attributes()).containsEntry("reason", "No personal data in the reach");
        });
    }
}
