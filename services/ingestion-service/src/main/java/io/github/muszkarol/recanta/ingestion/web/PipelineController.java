package io.github.muszkarol.recanta.ingestion.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineStore;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class PipelineController {

    private final PipelineStore pipelines;

    PipelineController(PipelineStore pipelines) {
        this.pipelines = pipelines;
    }

    @GetMapping("/uploads/{versionId}/pipeline")
    PipelineRun pipeline(@AuthenticationPrincipal Jwt jwt, @PathVariable String versionId) {
        return pipelines.find(CallerContext.from(jwt).tenantId(), versionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No pipeline for " + versionId));
    }

    /** Lists runs without their steps, for example {@code ?state=STALLED} for versions that need attention. */
    @GetMapping("/pipeline/runs")
    List<PipelineRun> runs(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Nullable RunState state,
            @RequestParam(defaultValue = "50") int limit) {
        return pipelines.list(CallerContext.from(jwt).tenantId(), state, Math.clamp(limit, 1, 200));
    }
}
