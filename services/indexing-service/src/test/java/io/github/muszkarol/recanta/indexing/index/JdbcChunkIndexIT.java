package io.github.muszkarol.recanta.indexing.index;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.testcontainers.utility.DockerImageName;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class JdbcChunkIndexIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg18").asCompatibleSubstituteFor("postgres"));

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
    void upsertsAndUpdatesStatusesButNeverUnrecalls() {
        var index = new JdbcChunkIndex(jdbc);
        float[] vector = new float[1024];
        vector[0] = 1f;
        index.upsert(List.of(new IndexedChunk("chk_it_000", "acme", "spc_1", "doc_1", "ver_it", 0, 1,
                PointStatus.INDEXED, "PSEUDONYMIZED", "bge-m3", "pl", "Zwroty", "Zwrot w ciągu 30 dni", 5, vector,
                Instant.parse("2026-11-23T09:00:00Z"))));

        assertThat(index.countForVersion("acme", "ver_it")).isEqualTo(1);
        assertThat(index.setStatusForVersions("acme", List.of("ver_it"), PointStatus.PUBLISHED)).isEqualTo(1);
        assertThat(index.setStatusForChunks("acme", List.of("chk_it_000"), PointStatus.RECALLED)).isEqualTo(1);
        assertThat(index.setStatusForVersions("acme", List.of("ver_it"), PointStatus.PUBLISHED)).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM chunk_vector WHERE tsv @@ plainto_tsquery('simple', 'zwrot')")
                .query(Integer.class).single()).isEqualTo(1);
    }
}
