package io.github.muszkarol.recanta.ingestion.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.ingestion.pipeline.PipelineRun.RunState;
import java.time.Instant;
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
class JdbcPipelineStoreIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant T0 = Instant.parse("2026-12-12T08:00:00Z");

    static JdbcPipelineStore store;
    static JdbcClient jdbc;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
        store = new JdbcPipelineStore(jdbc);
    }

    private static void upload(String tenant, String space, String document, String version) {
        jdbc.sql("""
                INSERT INTO upload (version_id, tenant_id, space_id, document_id, number, title, filename,
                    content_type, size_bytes, sha256, raw_uri, status, uploaded_by, uploaded_at)
                VALUES (:version, :tenant, :space, :document, 1, 'Returns policy', 'f.txt', 'text/plain', 1, :sha,
                    'mem://raw', 'EXTRACTED', 'u', now())
                """)
                .param("version", version).param("tenant", tenant).param("space", space).param("document", document)
                .param("sha", "0".repeat(64)).update();
    }

    private static StageReached step(Stage stage, int minute) {
        return new StageReached(stage, T0.plusSeconds(60L * minute), stage.name().toLowerCase());
    }

    @Test
    void buildsTheTimelineAndClearsAStallWhenTheVersionMovesOn() {
        store.record("acme", "doc_1", "ver_1", step(Stage.EXTRACTED, 2), Stage.EXTRACTED, T0);
        store.record("acme", "doc_1", "ver_1", step(Stage.UPLOADED, 0), Stage.EXTRACTED, T0);
        store.markStalled("ver_1", Stage.EXTRACTED, T0.plusSeconds(120), T0.plusSeconds(3000));

        PipelineRun stalled = store.find("acme", "ver_1").orElseThrow();
        assertThat(stalled.state()).isEqualTo(RunState.STALLED);
        assertThat(stalled.startedAt()).isEqualTo(T0);
        assertThat(stalled.steps()).extracting(StageReached::stage).containsExactly(Stage.UPLOADED, Stage.EXTRACTED);

        store.record("acme", "doc_1", "ver_1", step(Stage.UPLOADED, 0), Stage.EXTRACTED, T0);
        assertThat(store.find("acme", "ver_1").orElseThrow().state()).isEqualTo(RunState.STALLED);

        store.record("acme", "doc_1", "ver_1", step(Stage.CLEANED, 60), Stage.CLEANED, T0.plusSeconds(3600));
        PipelineRun running = store.find("acme", "ver_1").orElseThrow();
        assertThat(running.state()).isEqualTo(RunState.RUNNING);
        assertThat(running.stalledSince()).isNull();
        assertThat(running.steps()).hasSize(3);
        assertThat(store.find("globex", "ver_1")).isEmpty();
    }

    @Test
    void linksReviewsBeforeOrAfterTheFirstStepAndFinishes() {
        store.linkReview("acme", "doc_2", "ver_2", "rvt_2", T0);
        store.record("acme", "doc_2", "ver_2", step(Stage.IN_REVIEW, 5), Stage.IN_REVIEW, T0);
        store.record("acme", "doc_3", "ver_3", step(Stage.UPLOADED, 0), Stage.UPLOADED, T0);
        store.linkReview("acme", "doc_3", "ver_3", "rvt_3", T0);

        assertThat(store.versionOfReview("rvt_2")).contains("ver_2");
        assertThat(store.versionOfReview("rvt_3")).contains("ver_3");
        assertThat(store.find("acme", "ver_3").orElseThrow().stage()).isEqualTo(Stage.UPLOADED);

        store.finish("ver_2", RunState.REJECTED, T0.plusSeconds(600));
        PipelineRun rejected = store.find("acme", "ver_2").orElseThrow();
        assertThat(rejected.state()).isEqualTo(RunState.REJECTED);
        assertThat(rejected.finishedAt()).isEqualTo(T0.plusSeconds(600));
        upload("acme", "spc_1", "doc_2", "ver_2");
        assertThat(store.list("acme", RunState.REJECTED, Set.of("spc_1"), 10)).singleElement()
                .satisfies(listed -> {
                    assertThat(listed.run().versionId()).isEqualTo("ver_2");
                    assertThat(listed.title()).isEqualTo("Returns policy");
                    assertThat(JsonMapper.builder().build().writeValueAsString(listed))
                            .contains("\"versionId\":\"ver_2\"", "\"number\":1").doesNotContain("\"run\"");
                });
        assertThat(store.list("acme", RunState.REJECTED, Set.of("spc_2"), 10)).isEmpty();
        assertThat(store.list("acme", RunState.REJECTED, Set.of(), 10)).isEmpty();
        assertThat(store.list("globex", RunState.REJECTED, Set.of("spc_1"), 10)).isEmpty();
        store.markStalled("ver_2", Stage.IN_REVIEW, T0, T0);
        assertThat(store.find("acme", "ver_2").orElseThrow().state()).isEqualTo(RunState.REJECTED);
    }
}
