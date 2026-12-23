package io.github.muszkarol.recanta.retrieval.adapter.in.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.RetrievalService;
import io.github.muszkarol.recanta.retrieval.application.port.in.ChunkResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.Simulation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Service-to-service only: search as another caller would now, for answer remediation. Records no usage. */
@RestController
class SimulationController {

    private final RetrievalService retrieval;

    SimulationController(RetrievalService retrieval) {
        this.retrieval = retrieval;
    }

    record SimulateRequest(@NotBlank @Size(max = 4000) @Pattern(regexp = KnowledgeController.NO_NUL) String query,
            @Nullable String userId, @NotBlank String agentId, @Nullable String purpose,
            @Nullable @Size(max = 20) List<String> versionIds, @Nullable @Min(1) @Max(50) Integer topK,
            @Nullable String model, @NotBlank @Size(max = 200) String reason) {}

    record SimulateResult(List<ChunkResult> results) {}

    @PostMapping("/internal/retrieval/simulate")
    SimulateResult simulate(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SimulateRequest r) {
        return new SimulateResult(retrieval.simulate(CallerContext.from(jwt), new Simulation(r.query(), r.userId(),
                r.agentId(), r.purpose(), r.versionIds() == null ? List.of() : r.versionIds(),
                r.topK() == null ? 8 : r.topK(), r.model(), r.reason())));
    }
}
