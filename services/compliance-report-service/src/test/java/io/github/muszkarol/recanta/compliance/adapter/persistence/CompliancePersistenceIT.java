package io.github.muszkarol.recanta.compliance.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.compliance.domain.Assessment;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.compliance.domain.Facts;
import io.github.muszkarol.recanta.compliance.domain.Measure;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.compliance.domain.TimelineEntry;
import io.github.muszkarol.recanta.compliance.domain.TimelineKind;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class CompliancePersistenceIT {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcClient jdbc;
    static JdbcComplianceStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
        store = new JdbcComplianceStore(jdbc, JsonMapper.builder().build());
    }

    static Facts facts(String recallId) {
        return new Facts(recallId, RecallType.LEAK, Severity.HIGH, "PESEL \"leak\"", "CONTAINED", T0, T0,
                T0.plus(Duration.ofHours(72)), "imp_1", "h".repeat(64), 3, List.of("PESEL"), 9, 1, 2, 0, 3, 2, false,
                "dpo@acme.test", List.of(new Measure(T0, "Recall opened")));
    }

    @Test
    void keepsOneReportPerRecallAndClaimsDueOnes() {
        assertThat(store.createIfAbsent(BreachReport.pending("brp_1", "acme", "rcl_1", T0))).isTrue();
        assertThat(store.createIfAbsent(BreachReport.pending("brp_x", "acme", "rcl_1", T0))).isFalse();
        store.createIfAbsent(BreachReport.pending("brp_2", "acme", "rcl_2", T0.plusSeconds(600)));

        List<BreachReport> due = store.claimDue(T0, Duration.ofMinutes(2), 10);

        assertThat(due).extracting(BreachReport::reportId).containsExactly("brp_1");
        assertThat(store.claimDue(T0, Duration.ofMinutes(2), 10)).isEmpty();
        assertThat(store.find("acme", "brp_1").orElseThrow().nextAttemptAt()).isEqualTo(T0.plusSeconds(120));
        assertThat(store.find("other", "brp_1")).isEmpty();
        assertThat(store.findByRecall("acme", "rcl_2").orElseThrow().reportId()).isEqualTo("brp_2");
    }

    @Test
    void storesVersionsDecisionsAndExports() {
        store.createIfAbsent(BreachReport.pending("brp_3", "acme", "rcl_3", T0));
        BreachReport draft = store.find("acme", "brp_3").orElseThrow().withVersion(1, T0, BreachRisk.RISK, T0);
        var assessment = new Assessment(BreachRisk.RISK, "Fraud", "Monitor", "dpo@acme.test", null, "dana", T0);
        store.saveVersion(new ReportVersion("brp_3", 1, facts("rcl_3"), assessment, "v".repeat(64), "dana", T0));
        store.save(draft);
        store.save(draft.decide(BreachDecision.NOTIFY, "Risk", assessment, "dana", T0.plusSeconds(60)));
        var export = new ExportRecord("bex_1", "acme", "brp_3", 1, ExportFormat.PDF, "s3://b/k", "s".repeat(64), 42,
                "dana", T0);
        store.save(export);

        BreachReport decided = store.find("acme", "brp_3").orElseThrow();
        assertThat(decided.status()).isEqualTo(ReportStatus.DECIDED);
        assertThat(decided.deadline()).isEqualTo(T0.plus(Duration.ofHours(72)));
        assertThat(decided.decision().decision()).isEqualTo(BreachDecision.NOTIFY);
        assertThat(decided.decision().decidedAt()).isEqualTo(T0.plusSeconds(60));
        ReportVersion v1 = store.version("brp_3", 1).orElseThrow();
        assertThat(v1.facts()).isEqualTo(facts("rcl_3"));
        assertThat(v1.assessment()).isEqualTo(assessment);
        assertThat(store.list("acme", ReportStatus.DECIDED, 10)).extracting(BreachReport::reportId)
                .contains("brp_3");
        assertThat(store.exports("acme", "brp_3")).containsExactly(export);
        assertThat(store.export("acme", "brp_3", "bex_1")).contains(export);
        assertThatThrownBy(() -> store.saveVersion(new ReportVersion("brp_3", 1, facts("rcl_3"), null, "x", "dana",
                T0))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void linksAcknowledgementsThatArriveBeforeTheirRevocation() {
        store.append(new TimelineEntry("evt_ack", "acme", null, "rev_1", TimelineKind.REVOCATION_ACKED,
                T0.plusSeconds(60), "agt_a", Map.of("party", "agt_a", "removed", "2")));
        store.append(new TimelineEntry("evt_issued", "acme", "rcl_4", "rev_1", TimelineKind.REVOCATION_ISSUED, T0,
                "recall-workflow", Map.of("party", "agt_a")));
        store.append(new TimelineEntry("evt_issued", "acme", "rcl_4", "rev_1", TimelineKind.REVOCATION_ISSUED, T0,
                "recall-workflow", Map.of("party", "agt_a")));
        store.append(new TimelineEntry("evt_other", "acme", "rcl_5", null, TimelineKind.RECALL_OPENED, T0, "stefan",
                Map.of()));

        List<TimelineEntry> timeline = store.timeline("acme", "rcl_4");

        assertThat(timeline).extracting(TimelineEntry::eventId).containsExactly("evt_issued", "evt_ack");
        assertThat(timeline.getLast().details()).containsEntry("removed", "2");
        assertThat(store.recallOfRevocation("acme", "rev_1")).isEqualTo("rcl_4");
        assertThat(store.timeline("other", "rcl_4")).isEmpty();
    }
}
