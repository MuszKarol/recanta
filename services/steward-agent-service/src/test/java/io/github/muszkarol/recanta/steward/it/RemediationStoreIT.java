package io.github.muszkarol.recanta.steward.it;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.steward.remediation.ItemOutcome;
import io.github.muszkarol.recanta.steward.remediation.JdbcRemediationStore;
import io.github.muszkarol.recanta.steward.remediation.RemediationItem;
import io.github.muszkarol.recanta.steward.remediation.RemediationRun;
import io.github.muszkarol.recanta.steward.remediation.RunStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class RemediationStoreIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    static JdbcRemediationStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        store = new JdbcRemediationStore(JdbcClient.create(ds));
    }

    @Test
    void runsAreClaimedOnceAndItemsKeptOnce() {
        RemediationRun run = RemediationRun.queued("rmd_1", "acme", "rcl_1", T0);
        assertThat(store.insert(run)).isTrue();
        assertThat(store.insert(RemediationRun.queued("rmd_2", "acme", "rcl_1", T0))).isFalse();

        assertThat(store.claimDue(T0, Duration.ofMinutes(5))).get().extracting(RemediationRun::runId)
                .isEqualTo("rmd_1");
        assertThat(store.claimDue(T0.plusSeconds(60), Duration.ofMinutes(5))).isEmpty();
        assertThat(store.claimDue(T0.plusSeconds(400), Duration.ofMinutes(5))).isPresent();

        store.insert(new RemediationItem("rmd_1", "ans_1", "acme", ItemOutcome.CHANGED, "Figures", "q", "o", "c",
                false, T0));
        store.insert(new RemediationItem("rmd_1", "ans_1", "acme", ItemOutcome.FAILED, null, null, null, null,
                false, T0));
        assertThat(store.answered("rmd_1")).containsExactly("ans_1");
        assertThat(store.exclude("rmd_1", "ans_1", true)).isTrue();
        assertThat(store.items("rmd_1")).singleElement().satisfies(i -> {
            assertThat(i.outcome()).isEqualTo(ItemOutcome.CHANGED);
            assertThat(i.excluded()).isTrue();
            assertThat(i.corrects()).isFalse();
        });

        RemediationRun proposed = run.proposed("ver_2", List.of("spc_1"), 1, 1, false, false, T0);
        store.save(proposed);
        RemediationRun stored = store.find("acme", "rmd_1").orElseThrow();
        assertThat(stored.status()).isEqualTo(RunStatus.PROPOSED);
        assertThat(stored.spaceIds()).containsExactly("spc_1");
        assertThat(stored.proposedAt()).isEqualTo(T0);
        assertThat(store.claimDue(T0.plusSeconds(3600), Duration.ofMinutes(5))).isEmpty();
        assertThat(store.find("globex", "rmd_1")).isEmpty();
        assertThat(store.forRecall("acme", "rcl_1")).hasSize(1);
        assertThat(store.recent("acme", 10)).hasSize(1);
    }
}
