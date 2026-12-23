package io.github.muszkarol.recanta.lineage.impact;

import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.T0;
import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.TENANT;
import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.versionScope;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.lineage.graph.JdbcGraphStore;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class LineagePersistenceIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcClient jdbc;
    static final JsonMapper JSON = JsonMapper.builder().build();

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
        JdbcGraphStore graph = new JdbcGraphStore(jdbc, JSON);
        LineageFixtures.populate(graph);
        LineageFixtures.populate(graph);
    }

    @Test
    void sqlGraphGivesTheSameReachAsTheReference() {
        var calculator = new ImpactCalculator(new JdbcGraphStore(jdbc, JSON));
        var reference = new ImpactCalculator(LineageFixtures.graph());

        ImpactCalculator.Result fromSql = calculator.compute(TENANT, versionScope("ver_1"), T0.plusSeconds(86_400), 3);

        assertThat(fromSql).isEqualTo(reference.compute(TENANT, versionScope("ver_1"), T0.plusSeconds(86_400), 3));
        assertThat(calculator.compute("globex", versionScope("ver_1"), T0.plusSeconds(86_400), 3).exposures())
                .isEmpty();
    }

    @Test
    void storedSnapshotVerifiesAndRejectsTampering() {
        var service = new ImpactService(new ImpactCalculator(new JdbcGraphStore(jdbc, JSON)),
                new JdbcImpactStore(jdbc, JSON), new ReportHasher(), e -> { },
                Clock.fixed(T0.plusSeconds(86_400), ZoneOffset.UTC), 3, 5, 100);
        var steward = new CallerContext(TENANT, "steward-1", null, "console", null, null, null,
                Set.of(ImpactService.COMPUTE_SCOPE));

        ImpactReport report = service.compute(steward, versionScope("ver_1"));

        assertThat(service.verify(steward, report.impactId())).isTrue();
        assertThat(service.exposures(steward, report.impactId(), ExposureLevel.DELIVERED, PartyType.USER, 0, 10)
                .items()).extracting(Exposure::partyId).containsExactly("dave");
        jdbc.sql("UPDATE impact_exposure SET level = 'RETRIEVED' WHERE impact_id = :id").param("id", report.impactId())
                .update();
        assertThat(service.verify(steward, report.impactId())).isTrue();
        jdbc.sql("ALTER TABLE impact_report DISABLE RULE impact_report_no_update").update();
        jdbc.sql("UPDATE impact_report SET computed_by = 'mallory' WHERE impact_id = :id")
                .param("id", report.impactId()).update();
        assertThat(service.verify(steward, report.impactId())).isFalse();
    }
}
