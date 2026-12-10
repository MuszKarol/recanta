package io.github.muszkarol.recanta.compliance.adapter.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.compliance.application.BreachReports;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/breach-reports")
class BreachReportController {

    record DecisionRequest(@Nullable BreachDecision decision, @Nullable String justification) {}

    record ExportRequest(@Nullable ExportFormat format) {}

    private final BreachReports reports;

    BreachReportController(BreachReports reports) {
        this.reports = reports;
    }

    @GetMapping
    List<BreachReports.ReportView> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Nullable String recallId,
            @RequestParam(required = false) @Nullable ReportStatus status,
            @RequestParam(defaultValue = "50") int limit) {
        CallerContext caller = CallerContext.from(jwt);
        return recallId == null ? reports.list(caller, status, limit) : List.of(reports.byRecall(caller, recallId));
    }

    @GetMapping("/{reportId}")
    BreachReports.ReportView get(@AuthenticationPrincipal Jwt jwt, @PathVariable String reportId) {
        return reports.get(CallerContext.from(jwt), reportId);
    }

    @PostMapping("/{reportId}/refresh")
    BreachReports.ReportView refresh(@AuthenticationPrincipal Jwt jwt, @PathVariable String reportId) {
        return reports.refresh(CallerContext.from(jwt), reportId);
    }

    @PutMapping("/{reportId}/assessment")
    BreachReports.ReportView assess(@AuthenticationPrincipal Jwt jwt, @PathVariable String reportId,
            @RequestBody BreachReports.AssessmentInput input) {
        return reports.assess(CallerContext.from(jwt), reportId, input);
    }

    @PostMapping("/{reportId}/decision")
    BreachReports.ReportView decide(@AuthenticationPrincipal Jwt jwt, @PathVariable String reportId,
            @RequestBody DecisionRequest request) {
        return reports.decide(CallerContext.from(jwt), reportId, request.decision(), request.justification());
    }

    @GetMapping("/{reportId}/data-subjects")
    BreachReports.DataSubjects dataSubjects(@AuthenticationPrincipal Jwt jwt, @PathVariable String reportId) {
        return reports.dataSubjects(CallerContext.from(jwt), reportId);
    }

    @PostMapping("/{reportId}/exports")
    @ResponseStatus(HttpStatus.CREATED)
    ExportRecord export(@AuthenticationPrincipal Jwt jwt, @PathVariable String reportId,
            @RequestBody ExportRequest request) {
        return reports.export(CallerContext.from(jwt), reportId, request.format());
    }

    @GetMapping("/{reportId}/exports/{exportId}")
    ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt, @PathVariable String reportId,
            @PathVariable String exportId) {
        BreachReports.Download download = reports.download(CallerContext.from(jwt), reportId, exportId);
        ExportRecord export = download.export();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(export.format().contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(export.fileName()).build().toString())
                .header("X-Content-SHA256", export.sha256())
                .body(download.content());
    }
}
