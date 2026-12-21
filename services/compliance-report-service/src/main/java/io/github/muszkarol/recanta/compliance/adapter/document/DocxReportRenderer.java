package io.github.muszkarol.recanta.compliance.adapter.document;

import io.github.muszkarol.recanta.compliance.application.CompliancePorts;
import io.github.muszkarol.recanta.compliance.domain.Assessment;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.Decision;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.Facts;
import io.github.muszkarol.recanta.compliance.domain.Measure;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.docx4j.Docx4J;
import org.docx4j.fonts.BestMatchingMapper;
import org.docx4j.fonts.Mapper;
import org.docx4j.fonts.PhysicalFonts;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STBorder;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblBorders;
import org.docx4j.wml.TblPr;
import org.docx4j.wml.TblWidth;
import org.docx4j.wml.Tc;
import org.docx4j.wml.TcPr;
import org.docx4j.wml.Text;
import org.docx4j.wml.Tr;
import org.jspecify.annotations.Nullable;

/**
 * Renders a report version as DOCX with docx4j, and as PDF through docx4j's FO export. Every run names DejaVu
 * Sans, which covers Polish characters and ships with the runtime image's fontconfig.
 */
public class DocxReportRenderer implements CompliancePorts.Renderer {

    static final String FONT = "DejaVu Sans";
    private static final String FOR_THE_DPO = "[To be completed by the DPO]";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);
    private static final ObjectFactory WML = new ObjectFactory();
    private static final int PAGE_WIDTH_TWIPS = 9000;

    private final Mapper fonts;

    public DocxReportRenderer() {
        PhysicalFonts.setRegex(".*(DejaVu|Liberation).*");
        this.fonts = new BestMatchingMapper();
    }

    @Override
    public byte[] render(BreachReport report, ReportVersion version, ExportFormat format) {
        try {
            WordprocessingMLPackage pkg = document(report, version);
            var out = new ByteArrayOutputStream();
            switch (format) {
                case DOCX -> pkg.save(out);
                case PDF -> {
                    pkg.setFontMapper(fonts);
                    Docx4J.toPDF(pkg, out);
                }
                case EVIDENCE -> throw new IllegalArgumentException("Evidence is not a rendered document");
            }
            return out.toByteArray();
        } catch (Docx4JException e) {
            throw new IllegalStateException("Cannot render report " + report.reportId(), e);
        }
    }

    WordprocessingMLPackage document(BreachReport report, ReportVersion version) throws Docx4JException {
        Facts f = version.facts();
        @Nullable Assessment a = version.assessment();
        @Nullable Decision d = report.decision();
        boolean finalVersion = report.status() == ReportStatus.DECIDED && version.version() == report.version();

        WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
        MainDocumentPart main = pkg.getMainDocumentPart();
        main.getContent().add(paragraph("Personal data breach notification", true, 18));
        main.getContent().add(paragraph(finalVersion
                ? "Final version, decided " + time(d.decidedAt()) + " by " + d.decidedBy()
                : "Draft for the DPO, not for submission", false, 11));

        main.getContent().add(table(List.of(
                row("Report", report.reportId()),
                row("Recall", f.recallId() + " (" + f.recallType() + ", " + f.severity() + ", " + f.recallStatus()
                        + ")"),
                row("Version", version.version() + ", SHA-256 " + version.hash().substring(0, 16)),
                row("Breach identified", time(f.awarenessAt())),
                row("Notification deadline", time(f.deadline()) + " (72 hours, Art. 33(1))"),
                row("Prepared", time(version.createdAt()) + " by " + version.createdBy()))));

        heading(main, "1. Nature of the breach (Art. 33(3)(a))");
        main.getContent().add(paragraph(f.reason(), false, 11));
        String atLeast = f.truncated() ? "at least " : "about ";
        main.getContent().add(table(List.of(
                row("Categories of personal data",
                        f.dataCategories().isEmpty() ? "-" : String.join(", ", f.dataCategories())),
                row("Data subjects concerned", atLeast + f.dataSubjects()),
                row("Records concerned", atLeast + f.records() + " retrievals and answers"))));

        heading(main, "2. Recipients of the data");
        main.getContent().add(table(List.of(
                row("AI agents", Long.toString(f.agents())),
                row("Internal users", Long.toString(f.users())),
                row("External recipients", Long.toString(f.external())),
                row("Answers built on the data", f.answers() + ", of which " + f.citedAnswers() + " cite it"))));

        heading(main, "3. Contact point (Art. 33(3)(b))");
        main.getContent().add(paragraph(a == null ? f.dpoContact() : a.dpoContact(), false, 11));

        heading(main, "4. Likely consequences (Art. 33(3)(c))");
        main.getContent().add(paragraph(a == null ? FOR_THE_DPO : a.consequences(), false, 11));

        heading(main, "5. Measures taken and proposed (Art. 33(3)(d))");
        List<Tr> measures = new ArrayList<>();
        for (Measure m : f.measures()) {
            measures.add(row(time(m.at()), m.description()));
        }
        if (!measures.isEmpty()) {
            main.getContent().add(table(measures));
        }
        main.getContent().add(paragraph("Proposed: " + (a == null ? FOR_THE_DPO : a.measuresProposed()), false, 11));

        heading(main, "6. Risk assessment and decision");
        List<Tr> decision = new ArrayList<>();
        decision.add(row("Risk to data subjects", a == null ? FOR_THE_DPO : risk(a.risk())));
        decision.add(row("Communication to data subjects (Art. 34)",
                a == null ? FOR_THE_DPO : a.risk() == BreachRisk.HIGH ? "Required" : "Not required"));
        if (a != null && a.delayReason() != null) {
            decision.add(row("Reasons for the delay", a.delayReason()));
        }
        if (finalVersion) {
            decision.add(row("Decision", d.decision().name() + (d.late() ? " (after the deadline)" : "")));
            decision.add(row("Justification", d.justification()));
        }
        main.getContent().add(table(decision));

        main.getContent().add(paragraph("Prepared by Recanta from recall, reach and trace data (impact report "
                + f.impactId() + ", SHA-256 " + f.impactHash() + "). The legal assessment and the decision to "
                + "notify belong to the DPO; Recanta does not submit anything to the supervisory authority.",
                false, 8));
        return pkg;
    }

    private static String risk(BreachRisk risk) {
        return switch (risk) {
            case NONE -> "Unlikely to result in a risk";
            case RISK -> "Risk";
            case HIGH -> "High risk";
        };
    }

    private static String time(Instant at) {
        return TIME.format(at);
    }

    private static void heading(MainDocumentPart main, String text) {
        main.getContent().add(paragraph(text, true, 13));
    }

    static P paragraph(String text, boolean bold, int points) {
        P p = WML.createP();
        String[] lines = text.split("\\R", -1);
        R r = WML.createR();
        r.setRPr(runProperties(bold, points));
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                r.getContent().add(WML.createBr());
            }
            Text t = WML.createText();
            t.setValue(lines[i]);
            t.setSpace("preserve");
            r.getContent().add(t);
        }
        p.getContent().add(r);
        return p;
    }

    private static RPr runProperties(boolean bold, int points) {
        RPr rpr = WML.createRPr();
        RFonts rfonts = WML.createRFonts();
        rfonts.setAscii(FONT);
        rfonts.setHAnsi(FONT);
        rfonts.setCs(FONT);
        rfonts.setEastAsia(FONT);
        rpr.setRFonts(rfonts);
        HpsMeasure size = WML.createHpsMeasure();
        size.setVal(BigInteger.valueOf(points * 2L));
        rpr.setSz(size);
        if (bold) {
            rpr.setB(new BooleanDefaultTrue());
        }
        return rpr;
    }

    private static Tr row(String label, String value) {
        Tr tr = WML.createTr();
        tr.getContent().add(cell(label, true, PAGE_WIDTH_TWIPS / 3));
        tr.getContent().add(cell(value, false, PAGE_WIDTH_TWIPS * 2 / 3));
        return tr;
    }

    private static Tc cell(String text, boolean bold, int widthTwips) {
        Tc tc = WML.createTc();
        TcPr pr = WML.createTcPr();
        TblWidth width = WML.createTblWidth();
        width.setW(BigInteger.valueOf(widthTwips));
        width.setType("dxa");
        pr.setTcW(width);
        tc.setTcPr(pr);
        tc.getContent().add(paragraph(text, bold, 10));
        return tc;
    }

    private static Tbl table(List<Tr> rows) {
        Tbl tbl = WML.createTbl();
        TblPr pr = WML.createTblPr();
        TblBorders borders = WML.createTblBorders();
        borders.setTop(border());
        borders.setBottom(border());
        borders.setLeft(border());
        borders.setRight(border());
        borders.setInsideH(border());
        borders.setInsideV(border());
        pr.setTblBorders(borders);
        tbl.setTblPr(pr);
        tbl.getContent().addAll(rows);
        return tbl;
    }

    private static CTBorder border() {
        CTBorder b = WML.createCTBorder();
        b.setVal(STBorder.SINGLE);
        b.setSz(BigInteger.valueOf(4));
        b.setColor("A0A7B4");
        return b;
    }
}
