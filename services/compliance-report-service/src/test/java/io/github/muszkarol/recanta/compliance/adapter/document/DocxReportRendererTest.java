package io.github.muszkarol.recanta.compliance.adapter.document;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.compliance.domain.Assessment;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.Facts;
import io.github.muszkarol.recanta.compliance.domain.Measure;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.jupiter.api.Test;

class DocxReportRendererTest {

    static final Instant AWARE = Instant.parse("2026-12-01T08:00:00Z");
    static final Instant T0 = Instant.parse("2026-12-01T09:30:00Z");

    final DocxReportRenderer renderer = new DocxReportRenderer();

    static Facts facts() {
        return new Facts("rcl_1", RecallType.LEAK, Severity.CRITICAL, "Numery PESEL w FAQ działu kadr\nwersja 3",
                "CONTAINED", T0, AWARE, AWARE.plusSeconds(72 * 3600), "imp_1", "f".repeat(64), 14,
                List.of("PESEL", "HEALTH"), 40, 2, 5, 1, 9, 6, true, "[DPO name and contact details]",
                List.of(new Measure(T0, "Recall opened by stefan: PESEL"),
                        new Measure(T0.plusSeconds(600), "Revocation sent to 2 agents")));
    }

    static ReportVersion version(int number, Assessment assessment) {
        return new ReportVersion("brp_1", number, facts(), assessment, "a".repeat(64), "dana", T0);
    }

    static String text(byte[] docx) throws Exception {
        var pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
        return pkg.getMainDocumentPart().getXML().replaceAll("<[^>]+>", " ");
    }

    @Test
    void aDraftShowsTheFactsAndLeavesTheDpoPartsOpen() throws Exception {
        BreachReport report = BreachReport.pending("brp_1", "acme", "rcl_1", T0).withVersion(1, AWARE, null, T0);

        String text = text(renderer.render(report, version(1, null), ExportFormat.DOCX));

        assertThat(text).contains("Personal data breach notification", "Draft for the DPO, not for submission",
                "Numery PESEL w FAQ działu kadr", "wersja 3", "PESEL, HEALTH", "at least 14", "at least 40",
                "2026-12-04 08:00 UTC", "Revocation sent to 2 agents", "[To be completed by the DPO]",
                "[DPO name and contact details]", "f".repeat(64));
        assertThat(text).doesNotContain("Justification");
    }

    @Test
    void theFinalVersionCarriesTheDecision() throws Exception {
        var assessment = new Assessment(BreachRisk.HIGH, "Identity theft", "Inform the people concerned",
                "Dana Nowak, dpo@acme.test", "Confirmed only on day four", "dana", T0);
        BreachReport report = BreachReport.pending("brp_1", "acme", "rcl_1", T0).withVersion(1, AWARE, null, T0)
                .withVersion(2, AWARE, BreachRisk.HIGH, T0)
                .decide(BreachDecision.NOTIFY, "High risk", assessment, "dana", AWARE.plusSeconds(80 * 3600));

        String text = text(renderer.render(report, version(2, assessment), ExportFormat.DOCX));

        assertThat(text).contains("Final version, decided 2026-12-04 16:00 UTC by dana", "High risk", "Required",
                "Identity theft", "Confirmed only on day four", "NOTIFY (after the deadline)", "Dana Nowak");
        assertThat(text(renderer.render(report, version(1, null), ExportFormat.DOCX)))
                .contains("Draft for the DPO");
    }

    @Test
    void rendersAPdf() {
        BreachReport report = BreachReport.pending("brp_1", "acme", "rcl_1", T0).withVersion(1, AWARE, null, T0);

        byte[] pdf = renderer.render(report, version(1, null), ExportFormat.PDF);

        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(2_000);
    }
}
