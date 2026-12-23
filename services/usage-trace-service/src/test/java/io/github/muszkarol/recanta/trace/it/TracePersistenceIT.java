package io.github.muszkarol.recanta.trace.it;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.CitationRecorder;
import io.github.muszkarol.recanta.trace.chain.JdbcTraceStore;
import io.github.muszkarol.recanta.trace.chain.TraceRecorder;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
import java.time.Clock;
import java.time.ZoneOffset;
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
class TracePersistenceIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcClient jdbc;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
    }

    @Test
    void chainSurvivesTheRoundTripThroughPostgres() {
        var store = new JdbcTraceStore(jdbc, Clock.fixed(NOW, ZoneOffset.UTC));
        var ingest = new UsageIngestService(new TraceRecorder(store, Clock.fixed(NOW, ZoneOffset.UTC)));
        ingest.ingest(retrieved("evt_it_1", "req_it_1", "chk_1", "chk_2"));
        ingest.ingest(retrieved("evt_it_2", "req_it_2", "chk_3"));

        assertThat(new ChainVerifier(store).verify("acme")).satisfies(r -> {
            assertThat(r.intact()).isTrue();
            assertThat(r.checked()).isEqualTo(3);
        });
        assertThat(store.retrievedByRequests("acme", List.of("req_it_1"))).hasSize(2);
        assertThat(store.heads()).filteredOn(h -> h.tenantId().equals("acme")).singleElement()
                .satisfies(h -> assertThat(h.lastSeq()).isEqualTo(3));

        jdbc.sql("UPDATE knowledge_usage SET subject_id = 'mallory' WHERE seq = 2").update();
        assertThat(new ChainVerifier(store).verify("acme").firstBrokenSeq()).isEqualTo(2L);
    }

    @Test
    void chainsCitationsAfterTheRetrievals() {
        var store = new JdbcTraceStore(jdbc, Clock.fixed(NOW, ZoneOffset.UTC));
        var recorder = new TraceRecorder(store, Clock.fixed(NOW, ZoneOffset.UTC));
        Caller beta = new Caller("beta", "anna", "support-bot", "support-bot", null, null, null, List.of());
        new UsageIngestService(recorder).ingest(retrieved(beta, "evt_it_c", "req_it_c", "chk_c"));

        new CitationRecorder(store, recorder).record(new AnswerReported("ans_it_1", NOW, beta, List.of("req_it_c"),
                "e".repeat(64), List.of("chk_c"), List.of(), List.of(), false));

        assertThat(jdbc.sql("SELECT count(*) FROM knowledge_usage WHERE type = 'CITED' AND event_id = 'ans_it_1'")
                .query(Integer.class).single()).isEqualTo(1);
        assertThat(new ChainVerifier(store).verify("beta")).satisfies(r -> {
            assertThat(r.intact()).isTrue();
            assertThat(r.checked()).isEqualTo(2);
        });
    }
}
