package io.github.muszkarol.recanta.ingestion.connector;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.ingestion.connector.SyncedItem.ItemState;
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
class JdbcSourceStoreIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");

    static JdbcSourceStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        store = new JdbcSourceStore(JdbcClient.create(ds));
    }

    private static Source source(String id, String tenant, Instant next) {
        return new Source(id, tenant, "spc_1", "Policies " + id, "files", ConnectorKind.S3, "policies/", "owner-1",
                30, true, next, null, null, null, T0);
    }

    @Test
    void claimsDueSourcesOnceUntilTheLeaseIsReleasedOrExpires() {
        store.save(source("src_a", "acme", T0.minusSeconds(60)));
        store.save(source("src_b", "acme", T0.plusSeconds(3600)));

        List<Source> first = claim(T0);

        assertThat(first).extracting(Source::id).containsExactly("src_a");
        assertThat(first.getFirst().nextSyncAt()).isEqualTo(T0.plus(Duration.ofMinutes(30)));
        assertThat(claim(T0)).isEmpty();
        assertThat(claim(T0.plus(Duration.ofMinutes(9)))).isEmpty();
        assertThat(claim(T0.plus(Duration.ofMinutes(41)))).extracting(Source::id).containsExactly("src_a");

        store.release("src_a");
        store.save(store.find("acme", "src_a").orElseThrow().syncAt(T0));
        assertThat(claim(T0.plusSeconds(1))).extracting(Source::id).containsExactly("src_a");
    }

    /** Claims due sources, keeping only those of this test since the database is shared. */
    private static List<Source> claim(Instant now) {
        return store.claimDue(now, Duration.ofMinutes(10), 10).stream()
                .filter(s -> s.id().equals("src_a") || s.id().equals("src_b")).toList();
    }

    @Test
    void keepsItemsRunsAndTheLastOutcomeOfASource() {
        store.save(source("src_c", "acme", T0));
        store.saveItem(new SyncedItem("src_c", "policies/a.txt", "doc_1", "etag-1", ItemState.ACTIVE, null, T0));
        store.saveItem(new SyncedItem("src_c", "policies/b.zip", null, "etag-2", ItemState.SKIPPED, "type", T0));
        store.saveItem(new SyncedItem("src_c", "policies/a.txt", "doc_1", "etag-3", ItemState.ACTIVE, null, T0));
        var run = new SyncRun("run_1", "src_c", "acme", T0, T0.plusSeconds(5), RunStatus.PARTIAL, 1, 0, 0, 1, 0, 1,
                false, null, List.of("policies/c.txt: timeout"));

        store.finishRun(run);

        assertThat(store.item("src_c", "policies/a.txt").orElseThrow().fingerprint()).isEqualTo("etag-3");
        assertThat(store.activeItems("src_c")).hasSize(2);
        assertThat(store.runs("acme", "src_c", 10)).containsExactly(run);
        assertThat(store.runs("globex", "src_c", 10)).isEmpty();
        Source after = store.find("acme", "src_c").orElseThrow();
        assertThat(after.lastStatus()).isEqualTo(RunStatus.PARTIAL);
        assertThat(after.lastRunAt()).isEqualTo(T0.plusSeconds(5));
    }

    @Test
    void aDisabledSourceKeepsItsReasonAndIsNotClaimed() {
        store.save(source("src_d", "globex", T0.minusSeconds(1)));

        store.disable("src_d", "Owner owner-1 is no longer an editor of spc_1");
        store.finishRun(new SyncRun("run_2", "src_d", "globex", T0, T0, RunStatus.FAILED, 0, 0, 0, 0, 0, 0, false,
                null, List.of()));

        Source disabled = store.find("globex", "src_d").orElseThrow();
        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.lastError()).contains("no longer an editor");
        assertThat(store.claimDue(T0, Duration.ofMinutes(10), 10)).extracting(Source::id).doesNotContain("src_d");
        assertThat(store.list("globex")).extracting(Source::id).containsExactly("src_d");
    }
}
