package io.github.muszkarol.recanta.ingestion.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.ingestion.pipeline.ListedRun;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import io.github.muszkarol.recanta.ingestion.pipeline.PipelineStore;
import io.github.muszkarol.recanta.ingestion.upload.UploadService;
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
    private final UploadService uploads;

    PipelineController(PipelineStore pipelines, UploadService uploads) {
        this.pipelines = pipelines;
        this.uploads = uploads;
    }

    @GetMapping("/uploads/{versionId}/pipeline")
    PipelineRun pipeline(@AuthenticationPrincipal Jwt jwt, @PathVariable String versionId) {
        CallerContext caller = CallerContext.from(jwt);
        return uploads.visible(caller, versionId).flatMap(u -> pipelines.find(caller.tenantId(), versionId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No pipeline for " + versionId));
    }

    /** Lists runs without their steps, for example {@code ?state=STALLED} for versions that need attention. */
    @GetMapping("/pipeline/runs")
    List<ListedRun> runs(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Nullable RunState state,
            @RequestParam(defaultValue = "50") int limit) {
        CallerContext caller = CallerContext.from(jwt);
        return pipelines.list(caller.tenantId(), state, uploads.viewableSpaces(caller), Math.clamp(limit, 1, 200));
    }
}
