package io.github.muszkarol.recanta.lineage.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.lineage.impact.ExposureLevel;
import io.github.muszkarol.recanta.lineage.impact.ImpactReport;
import io.github.muszkarol.recanta.lineage.impact.ImpactScope;
import io.github.muszkarol.recanta.lineage.impact.ImpactService;
import io.github.muszkarol.recanta.lineage.impact.ImpactStore;
import io.github.muszkarol.recanta.lineage.impact.ImpactSummary;
import io.github.muszkarol.recanta.lineage.impact.PartyType;
import io.github.muszkarol.recanta.lineage.impact.Target;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** {@code ComputeImpact} over REST in the MVP (ADR 0007); the gRPC contract describes the same messages. */
@RestController
@RequestMapping("/api/impact")
class ImpactController {

    record ImpactView(String impactId, ImpactScope scope, List<Target> targets, ImpactSummary summary,
            Instant computedAt, String computedBy, String hash) {

        static ImpactView of(ImpactReport r) {
            return new ImpactView(r.impactId(), r.scope(), r.targets(), r.summary(), r.computedAt(), r.computedBy(),
                    r.hash());
        }
    }

    record Verification(String impactId, boolean valid) {}

    record DataSubjects(String impactId, List<String> tokens) {}

    private final ImpactService impact;

    ImpactController(ImpactService impact) {
        this.impact = impact;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ImpactView compute(@AuthenticationPrincipal Jwt jwt, @RequestBody ImpactScope scope) {
        return ImpactView.of(impact.compute(CallerContext.from(jwt), scope));
    }

    @GetMapping("/{impactId}")
    ImpactView get(@AuthenticationPrincipal Jwt jwt, @PathVariable String impactId) {
        return ImpactView.of(impact.get(CallerContext.from(jwt), impactId));
    }

    @GetMapping("/{impactId}/exposures")
    ImpactStore.ExposurePage exposures(@AuthenticationPrincipal Jwt jwt, @PathVariable String impactId,
            @RequestParam(required = false) @Nullable ExposureLevel minLevel,
            @RequestParam(required = false) @Nullable PartyType type,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        return impact.exposures(CallerContext.from(jwt), impactId, minLevel, type, page, size);
    }

    @GetMapping("/{impactId}/data-subjects")
    DataSubjects dataSubjects(@AuthenticationPrincipal Jwt jwt, @PathVariable String impactId) {
        return new DataSubjects(impactId, impact.dataSubjects(CallerContext.from(jwt), impactId));
    }

    @GetMapping("/{impactId}/verify")
    Verification verify(@AuthenticationPrincipal Jwt jwt, @PathVariable String impactId) {
        return new Verification(impactId, impact.verify(CallerContext.from(jwt), impactId));
    }
}
