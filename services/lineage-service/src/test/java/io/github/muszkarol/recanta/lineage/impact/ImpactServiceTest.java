package io.github.muszkarol.recanta.lineage.impact;

import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.TENANT;
import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.versionScope;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.lineage.LineageException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ImpactServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-23T09:10:00.123456Z");

    private final InMemoryImpactStore store = new InMemoryImpactStore();
    private final List<AuditEvent> audit = new ArrayList<>();
    private final ImpactService service = new ImpactService(new ImpactCalculator(LineageFixtures.graph()), store,
            new ReportHasher(), audit::add, Clock.fixed(NOW, ZoneOffset.UTC), 3, 5, 100);

    private static CallerContext caller(String... scopes) {
        return new CallerContext(TENANT, "steward-1", null, "console", null, null, null, Set.of(scopes));
    }

    @Test
    void storesAHashedSnapshotAndAuditsIt() {
        ImpactReport report = service.compute(caller(ImpactService.COMPUTE_SCOPE), versionScope("ver_1"));

        assertThat(report.impactId()).startsWith("imp_");
        assertThat(report.computedAt()).isEqualTo(Instant.parse("2026-11-23T09:10:00.123Z"));
        assertThat(report.hash()).hasSize(64);
        assertThat(service.verify(caller(ImpactService.READ_SCOPE), report.impactId())).isTrue();
        assertThat(audit).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("impact.computed");
            assertThat(e.attributes()).containsEntry("hash", report.hash()).containsEntry("recallId", "rcl_1");
        });
    }

    @Test
    void detectsATamperedSnapshot() {
        ImpactReport report = service.compute(caller(ImpactService.COMPUTE_SCOPE), versionScope("ver_1"));
        List<Exposure> fewer = report.exposures().subList(1, report.exposures().size());
        store.save(new ImpactReport(report.impactId(), report.tenantId(), report.scope(), report.targets(),
                report.summary(), fewer, report.computedAt(), report.computedBy(), report.hash()));

        assertThat(service.verify(caller(ImpactService.READ_SCOPE), report.impactId())).isFalse();
    }

    @Test
    void pagesExposuresFromALevel() {
        ImpactReport report = service.compute(caller(ImpactService.COMPUTE_SCOPE), versionScope("ver_1"));

        ImpactStore.ExposurePage page = service.exposures(caller(ImpactService.READ_SCOPE), report.impactId(),
                ExposureLevel.DELIVERED, null, 0, 2);

        assertThat(page.total()).isEqualTo(4);
        assertThat(page.items()).hasSize(2).allMatch(e -> e.level().compareTo(ExposureLevel.DELIVERED) >= 0);
    }

    @Test
    void listsDataSubjectPseudonymsOnlyWithTheirOwnScope() {
        ImpactReport report = service.compute(caller(ImpactService.COMPUTE_SCOPE), versionScope("ver_1"));
        audit.clear();

        assertThatThrownBy(() -> service.dataSubjects(caller(ImpactService.READ_SCOPE), report.impactId()))
                .isInstanceOfSatisfying(LineageException.class,
                        e -> assertThat(e.code()).isEqualTo(LineageException.Code.FORBIDDEN));
        List<String> tokens = service.dataSubjects(caller(ImpactService.SUBJECTS_SCOPE), report.impactId());

        assertThat(tokens).hasSize((int) report.summary().dataSubjects()).isSorted();
        assertThat(audit).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("impact.data_subjects_read");
            assertThat(e.attributes()).containsEntry("subjects", Integer.toString(tokens.size()));
        });
    }

    @Test
    void refusesCallersWithoutScopeAndInvalidScopes() {
        assertThatThrownBy(() -> service.compute(caller(ImpactService.READ_SCOPE), versionScope("ver_1")))
                .isInstanceOfSatisfying(LineageException.class,
                        e -> assertThat(e.code()).isEqualTo(LineageException.Code.FORBIDDEN));
        assertThatThrownBy(() -> service.compute(caller(ImpactService.COMPUTE_SCOPE),
                new ImpactScope(null, List.of(), List.of(), List.of(), List.of(), null, null, null)))
                .isInstanceOfSatisfying(LineageException.class,
                        e -> assertThat(e.code()).isEqualTo(LineageException.Code.INVALID));
        assertThatThrownBy(() -> service.compute(caller(ImpactService.COMPUTE_SCOPE),
                new ImpactScope(null, List.of("ver_1"), List.of(), List.of(), List.of(), null, null, 9)))
                .isInstanceOf(LineageException.class);
    }

    @Test
    void hidesReportsOfOtherTenants() {
        ImpactReport report = service.compute(caller(ImpactService.COMPUTE_SCOPE), versionScope("ver_1"));
        var other = new CallerContext("globex", "auditor", null, null, null, null, null,
                Set.of(ImpactService.READ_SCOPE));

        assertThatThrownBy(() -> service.get(other, report.impactId()))
                .isInstanceOfSatisfying(LineageException.class,
                        e -> assertThat(e.code()).isEqualTo(LineageException.Code.NOT_FOUND));
    }
}
