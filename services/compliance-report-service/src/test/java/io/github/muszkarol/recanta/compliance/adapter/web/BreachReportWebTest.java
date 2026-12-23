package io.github.muszkarol.recanta.compliance.adapter.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.compliance.application.BreachReports;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ComplianceException;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = BreachReportController.class)
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class BreachReportWebTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    BreachReports reports;

    static RequestPostProcessor dana() {
        return jwt().jwt(j -> j.subject("dana").claim("tenant_id", "acme").claim("scope", "recall:dpo"));
    }

    static BreachReports.ReportView view() {
        BreachReport report = BreachReport.pending("brp_1", "acme", "rcl_1", T0)
                .withVersion(1, T0, null, T0).withVersion(2, T0, BreachRisk.HIGH, T0);
        return new BreachReports.ReportView(report, 70L, null, List.of(), List.of());
    }

    @Test
    void needsAToken() throws Exception {
        mvc.perform(get("/api/breach-reports")).andExpect(status().isUnauthorized());
    }

    @Test
    void findsTheReportOfARecall() throws Exception {
        given(reports.byRecall(any(), eq("rcl_1"))).willReturn(view());

        mvc.perform(get("/api/breach-reports").param("recallId", "rcl_1").with(dana()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].report.reportId").value("brp_1"))
                .andExpect(jsonPath("$[0].report.deadline").value("2026-12-04T10:00:00Z"))
                .andExpect(jsonPath("$[0].hoursLeft").value(70));
    }

    @Test
    void passesTheAssessmentAndTheDecision() throws Exception {
        given(reports.assess(any(), eq("brp_1"), eq(new BreachReports.AssessmentInput(BreachRisk.HIGH, "Fraud",
                "Inform", "dpo@acme.test", null)))).willReturn(view());
        given(reports.decide(any(), eq("brp_1"), eq(BreachDecision.NOTIFY), eq("High risk"))).willReturn(view());

        mvc.perform(put("/api/breach-reports/brp_1/assessment").with(dana()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"risk":"HIGH","consequences":"Fraud","measuresProposed":"Inform",
                                 "dpoContact":"dpo@acme.test"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report.risk").value("HIGH"));
        mvc.perform(post("/api/breach-reports/brp_1/decision").with(dana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"NOTIFY\",\"justification\":\"High risk\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void mapsDomainErrors() throws Exception {
        given(reports.dataSubjects(any(), eq("brp_1"))).willThrow(new ComplianceException(
                ComplianceException.Code.CONFLICT, "People are informed under Art. 34 only when the risk is HIGH"));
        given(reports.get(any(), eq("brp_1"))).willThrow(new ComplianceException(
                ComplianceException.Code.FORBIDDEN, "Token lacks scope recall:read"));

        mvc.perform(get("/api/breach-reports/brp_1/data-subjects").with(dana()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        mvc.perform(get("/api/breach-reports/brp_1").with(dana()))
                .andExpect(status().isForbidden());
    }

    @Test
    void downloadsAnExportAsAnAttachment() throws Exception {
        var export = new ExportRecord("bex_1", "acme", "brp_1", 2, ExportFormat.PDF, "s3://b/k.pdf", "c".repeat(64),
                4, "dana", T0);
        given(reports.export(any(), eq("brp_1"), eq(ExportFormat.PDF))).willReturn(export);
        given(reports.download(any(), eq("brp_1"), eq("bex_1")))
                .willReturn(new BreachReports.Download(export, "%PDF".getBytes()));

        mvc.perform(post("/api/breach-reports/brp_1/exports").with(dana()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"format\":\"PDF\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sha256").value("c".repeat(64)));
        mvc.perform(get("/api/breach-reports/brp_1/exports/bex_1").with(dana()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"brp_1-v2.pdf\""))
                .andExpect(header().string("X-Content-SHA256", "c".repeat(64)))
                .andExpect(content().bytes("%PDF".getBytes()));
    }
}
