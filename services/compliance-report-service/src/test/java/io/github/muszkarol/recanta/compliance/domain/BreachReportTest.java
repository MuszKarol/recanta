package io.github.muszkarol.recanta.compliance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.compliance.domain.ComplianceException.Code;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class BreachReportTest {

    static final Instant AWARE = Instant.parse("2026-12-01T08:00:00Z");
    static final Instant T0 = AWARE.plus(Duration.ofHours(2));

    static Assessment assessment(BreachRisk risk, String delayReason) {
        return new Assessment(risk, "Identity theft is possible", "Rotate exposed identifiers", "dpo@acme.test",
                delayReason, "dana", T0);
    }

    static BreachReport draft() {
        return BreachReport.pending("brp_1", "acme", "rcl_1", T0).withVersion(1, AWARE, null, T0);
    }

    @Test
    void theFirstVersionOpensTheDraftAndStartsTheSeventyTwoHourClock() {
        BreachReport report = draft();

        assertThat(report.status()).isEqualTo(ReportStatus.DRAFT);
        assertThat(report.deadline()).isEqualTo(Instant.parse("2026-12-04T08:00:00Z"));
        assertThat(report.hoursLeft(T0)).isEqualTo(70);
        assertThat(report.hoursLeft(Instant.parse("2026-12-04T08:30:00Z"))).isEqualTo(-1);
        assertThatThrownBy(() -> report.withVersion(3, AWARE, null, T0)).isInstanceOf(ComplianceException.class);
    }

    @Test
    void aPendingReportCountsItsAttempts() {
        BreachReport pending = BreachReport.pending("brp_1", "acme", "rcl_1", T0);

        BreachReport later = pending.retryAt(T0.plusSeconds(60), "Reach not computed yet", T0);

        assertThat(later.attempts()).isEqualTo(1);
        assertThat(later.nextAttemptAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(later.notApplicable("No personal data", T0).status()).isEqualTo(ReportStatus.NOT_APPLICABLE);
        assertThat(pending.hoursLeft(T0)).isNull();
    }

    @Test
    void needsAnAssessmentAndAJustification() {
        assertThatThrownBy(() -> draft().decide(BreachDecision.NOTIFY, "Notify", null, "dana", T0))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.CONFLICT));
        assertThatThrownBy(() -> draft().decide(BreachDecision.NOTIFY, " ", assessment(BreachRisk.RISK, null),
                "dana", T0))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.INVALID));
    }

    @Test
    void aBreachWithRiskMustBeNotified() {
        assertThatThrownBy(() -> draft().decide(BreachDecision.NO_NOTIFICATION, "Internal only",
                assessment(BreachRisk.RISK, null), "dana", T0))
                .isInstanceOfSatisfying(ComplianceException.class,
                        e -> assertThat(e.getMessage()).contains("Art. 33(1)"));

        BreachReport decided = draft().decide(BreachDecision.NO_NOTIFICATION, "Encrypted, key not exposed",
                assessment(BreachRisk.NONE, null), "dana", T0);

        assertThat(decided.status()).isEqualTo(ReportStatus.DECIDED);
        assertThat(decided.risk()).isEqualTo(BreachRisk.NONE);
        assertThat(decided.decision().late()).isFalse();
    }

    @Test
    void aLateNotificationStatesTheReasonsForTheDelay() {
        Instant late = AWARE.plus(Duration.ofHours(80));

        assertThatThrownBy(() -> draft().decide(BreachDecision.NOTIFY, "Notify", assessment(BreachRisk.HIGH, null),
                "dana", late)).isInstanceOfSatisfying(ComplianceException.class,
                        e -> assertThat(e.getMessage()).contains("reasons for the delay"));

        BreachReport decided = draft().decide(BreachDecision.NOTIFY, "Notify",
                assessment(BreachRisk.HIGH, "Reach of external recipients took four days to confirm"), "dana", late);

        assertThat(decided.decision().late()).isTrue();
        assertThat(decided.decision().decidedBy()).isEqualTo("dana");
    }

    @Test
    void aDecisionIsFinal() {
        BreachReport decided = draft().decide(BreachDecision.NOTIFY, "Notify", assessment(BreachRisk.RISK, null),
                "dana", T0);

        assertThatThrownBy(() -> decided.withVersion(2, AWARE, BreachRisk.HIGH, T0))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.CONFLICT));
        assertThatThrownBy(() -> decided.decide(BreachDecision.NOTIFY, "Again", assessment(BreachRisk.RISK, null),
                "dana", T0)).isInstanceOf(ComplianceException.class);
    }

    @Test
    void anAssessmentNeedsEveryDpoField() {
        assertThatThrownBy(() -> new Assessment(BreachRisk.RISK, "", "Rotate", "dpo@acme.test", null, "dana", T0))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.INVALID));
        assertThat(assessment(BreachRisk.RISK, "  ").delayReason()).isNull();
    }
}
