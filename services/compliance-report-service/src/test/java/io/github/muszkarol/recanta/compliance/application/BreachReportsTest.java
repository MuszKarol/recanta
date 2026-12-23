package io.github.muszkarol.recanta.compliance.application;

import static io.github.muszkarol.recanta.compliance.application.ComplianceFixtures.caller;
import static io.github.muszkarol.recanta.compliance.application.ComplianceFixtures.dpo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ComplianceException;
import io.github.muszkarol.recanta.compliance.domain.ComplianceException.Code;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.TimelineEntry;
import io.github.muszkarol.recanta.compliance.domain.TimelineKind;
import io.github.muszkarol.recanta.contracts.events.BreachReportDecided;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class BreachReportsTest {

    final ComplianceFixtures f = new ComplianceFixtures();
    final BreachReports reports = f.reports;

    static BreachReports.AssessmentInput assessment(BreachRisk risk) {
        return new BreachReports.AssessmentInput(risk, "Identity theft is possible", "Rotate exposed identifiers",
                "Dana Nowak, dpo@acme.test", null);
    }

    @BeforeEach
    void draft() {
        f.drafted();
        f.published.clear();
        f.audit.clear();
    }

    @Test
    void readersSeeTheReportButOnlyTheDpoChangesIt() {
        var steward = caller("stefan", BreachReports.READ_SCOPE);

        assertThat(reports.get(steward, "brp_1").hoursLeft()).isEqualTo(71);
        assertThat(reports.byRecall(steward, "rcl_1").report().reportId()).isEqualTo("brp_1");
        assertThat(reports.list(steward, ReportStatus.DRAFT, 10)).hasSize(1);
        assertThatThrownBy(() -> reports.assess(steward, "brp_1", assessment(BreachRisk.RISK)))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.FORBIDDEN));
        assertThatThrownBy(() -> reports.get(caller("eve"), "brp_1")).isInstanceOf(ComplianceException.class);
        assertThatThrownBy(() -> reports.get(dpo(), "brp_9"))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.NOT_FOUND));
    }

    @Test
    void anAssessmentIsANewVersionAndRefreshKeepsIt() {
        var assessed = reports.assess(dpo(), "brp_1", assessment(BreachRisk.HIGH));

        assertThat(assessed.report().version()).isEqualTo(2);
        assertThat(assessed.report().risk()).isEqualTo(BreachRisk.HIGH);
        assertThat(assessed.current().assessment().assessedBy()).isEqualTo("dana");
        assertThat(assessed.versions()).extracting(BreachReports.VersionInfo::risk).containsExactly(null,
                BreachRisk.HIGH);

        f.store.append(new TimelineEntry("evt_1", "acme", "rcl_1", null, TimelineKind.RECALL_APPROVED,
                f.clock.now, "piotr", Map.of()));
        var refreshed = reports.refresh(dpo(), "brp_1");

        assertThat(refreshed.report().version()).isEqualTo(3);
        assertThat(refreshed.current().assessment().risk()).isEqualTo(BreachRisk.HIGH);
        assertThat(refreshed.current().facts().measures()).extracting(m -> m.description())
                .containsExactly("Recall approved by piotr");
        assertThat(refreshed.current().hash()).isNotEqualTo(assessed.current().hash());
        assertThat(f.published).extracting(e -> e.type()).containsExactly("breach.report.drafted",
                "breach.report.drafted");
    }

    @Test
    void theDecisionIsPublishedAndEndsTheDraft() {
        reports.assess(dpo(), "brp_1", assessment(BreachRisk.RISK));

        var decided = reports.decide(dpo(), "brp_1", BreachDecision.NOTIFY, "Risk to data subjects");

        assertThat(decided.report().status()).isEqualTo(ReportStatus.DECIDED);
        assertThat(f.published.getLast().payload()).isInstanceOfSatisfying(BreachReportDecided.class, e -> {
            assertThat(e.decision()).isEqualTo(BreachDecision.NOTIFY);
            assertThat(e.version()).isEqualTo(2);
            assertThat(e.late()).isFalse();
        });
        assertThat(f.audit.getLast().action()).isEqualTo("breach.report.decided");
        assertThatThrownBy(() -> reports.assess(dpo(), "brp_1", assessment(BreachRisk.HIGH)))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.CONFLICT));
    }

    @Test
    void lateDecisionsAreMarked() {
        f.clock.advance(Duration.ofHours(80));
        reports.assess(dpo(), "brp_1", new BreachReports.AssessmentInput(BreachRisk.RISK, "Fraud", "Monitor",
                "dpo@acme.test", "External recipients confirmed late"));

        var decided = reports.decide(dpo(), "brp_1", BreachDecision.NOTIFY, "Risk");

        assertThat(decided.report().decision().late()).isTrue();
        assertThat(decided.hoursLeft()).isNegative();
    }

    @Test
    void listsPeopleToInformOnlyForHighRisk() {
        assertThatThrownBy(() -> reports.dataSubjects(dpo(), "brp_1")).isInstanceOf(ComplianceException.class);
        reports.assess(dpo(), "brp_1", assessment(BreachRisk.RISK));
        assertThatThrownBy(() -> reports.dataSubjects(dpo(), "brp_1"))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.getMessage()).contains("Art. 34"));

        reports.assess(dpo(), "brp_1", assessment(BreachRisk.HIGH));
        var subjects = reports.dataSubjects(dpo(), "brp_1");

        assertThat(subjects.tokens()).containsExactly("tok_a", "tok_b");
        assertThat(f.audit.getLast()).satisfies(a -> {
            assertThat(a.action()).isEqualTo("breach.data_subjects_listed");
            assertThat(a.attributes()).containsEntry("subjects", "2");
        });
    }

    @Test
    void exportsGoToTheArchiveWithTheirHash() {
        ExportRecord docx = reports.export(dpo(), "brp_1", ExportFormat.DOCX);

        assertThat(docx.uri()).startsWith("s3://recanta-breach-reports/acme/rcl_1/brp_1/v1/bex_").endsWith(".docx");
        assertThat(docx.sha256()).isEqualTo(VersionHasher.sha256("DOCX brp_1 v1".getBytes(StandardCharsets.UTF_8)));
        var download = reports.download(dpo(), "brp_1", docx.exportId());
        assertThat(new String(download.content(), StandardCharsets.UTF_8)).isEqualTo("DOCX brp_1 v1");
        assertThat(reports.get(dpo(), "brp_1").exports()).containsExactly(docx);

        f.archive.objects.put(docx.uri(), "tampered".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> reports.download(dpo(), "brp_1", docx.exportId()))
                .isInstanceOfSatisfying(ComplianceException.class,
                        e -> assertThat(e.code()).isEqualTo(ComplianceException.Code.INTEGRITY));

        f.archive.objects.remove(docx.uri());
        assertThatThrownBy(() -> reports.download(dpo(), "brp_1", docx.exportId()))
                .isInstanceOfSatisfying(ComplianceException.class,
                        e -> assertThat(e.code()).isEqualTo(ComplianceException.Code.GONE))
                .hasMessageContaining("create a new export");
    }

    @Test
    void theEvidencePackageHashesEveryFile() throws IOException {
        f.impacts.valid = false;

        ExportRecord evidence = reports.export(dpo(), "brp_1", ExportFormat.EVIDENCE);

        Map<String, byte[]> files = new HashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(f.archive.get(evidence.uri()).orElseThrow()))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        }
        assertThat(files).containsOnlyKeys("report.json", "impact.json", "timeline.json", "manifest.json");
        JsonNode manifest = f.json.readTree(files.get("manifest.json"));
        assertThat(manifest.get("impactVerified").asBoolean()).isFalse();
        assertThat(manifest.get("versionHash").asString()).isEqualTo(f.store.version("brp_1", 1).orElseThrow().hash());
        for (String name : new String[] {"report.json", "impact.json", "timeline.json"}) {
            assertThat(manifest.get("files").get(name).asString()).isEqualTo(VersionHasher.sha256(files.get(name)));
        }
    }

    @Test
    void aPendingReportHasNothingToExport() {
        f.store.createIfAbsent(BreachReport.pending("brp_2", "acme", "rcl_2", f.clock.now));

        assertThatThrownBy(() -> reports.export(dpo(), "brp_2", ExportFormat.PDF))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.CONFLICT));
        assertThatThrownBy(() -> reports.export(dpo(), "brp_1", null))
                .isInstanceOfSatisfying(ComplianceException.class, e -> assertThat(e.code()).isEqualTo(Code.INVALID));
    }
}
