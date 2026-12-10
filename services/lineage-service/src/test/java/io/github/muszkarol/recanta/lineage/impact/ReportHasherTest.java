package io.github.muszkarol.recanta.lineage.impact;

import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.TENANT;
import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.versionScope;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ReportHasherTest {

    private final ReportHasher hasher = new ReportHasher();

    private ImpactReport report() {
        Instant at = Instant.parse("2026-11-23T09:10:00Z");
        ImpactCalculator.Result r = new ImpactCalculator(LineageFixtures.graph())
                .compute(TENANT, versionScope("ver_1"), at, 3);
        return new ImpactReport("imp_1", TENANT, versionScope("ver_1"), r.targets(), r.summary(), r.exposures(), at,
                "steward-1", "");
    }

    @Test
    void hashSurvivesAJsonRoundTrip() {
        ImpactReport report = report();
        JsonMapper plain = JsonMapper.builder().build();

        ImpactReport copy = plain.readValue(plain.writeValueAsString(report), ImpactReport.class);

        assertThat(hasher.hash(copy)).isEqualTo(hasher.hash(report));
    }

    @Test
    void anyChangeChangesTheHash() {
        ImpactReport report = report();
        ImpactReport otherAuthor = new ImpactReport(report.impactId(), report.tenantId(), report.scope(),
                report.targets(), report.summary(), report.exposures(), report.computedAt(), "steward-2", "");

        assertThat(hasher.hash(otherAuthor)).isNotEqualTo(hasher.hash(report));
        assertThat(hasher.canonical(report)).doesNotContain("\n").contains("\"agents\":3");
    }
}
