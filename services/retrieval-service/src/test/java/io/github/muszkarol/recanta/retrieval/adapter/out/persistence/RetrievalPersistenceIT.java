package io.github.muszkarol.recanta.retrieval.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import io.github.muszkarol.recanta.retrieval.domain.GrantStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
import org.testcontainers.utility.DockerImageName;

/** Runs against the real migrations of both retrieval-service and indexing-service, which owns chunk_vector. */
@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class RetrievalPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");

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
        Flyway.configure().dataSource(ds).table("flyway_vector_history").baselineOnMigrate(true).baselineVersion("0")
                .locations("filesystem:../indexing-service/src/main/resources/db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
    }

    private static void chunk(String id, String space, int level, String status, String content, float first) {
        float[] v = new float[1024];
        v[0] = first;
        v[1] = 1 - first;
        jdbc.sql("""
                INSERT INTO chunk_vector (chunk_id, tenant_id, space_id, document_id, version_id, position,
                    classification, status, anonymization, embedding_model, lang, title, content, token_count,
                    embedding, indexed_at)
                VALUES (:id, 'acme', :space, 'doc_' || :id, 'ver_' || :id, 0, :level, :status, 'PSEUDONYMIZED',
                    'bge-m3', 'pl', 'Zwroty', :content, 10, CAST(:v AS vector), now())
                """)
                .param("id", id).param("space", space).param("level", level).param("status", status)
                .param("content", content).param("v", JdbcChunkSearch.vectorLiteral(v)).update();
    }

    @Test
    void hybridQueriesHonourSpacesLevelsAndStatus() {
        chunk("a", "spc_1", 1, "PUBLISHED", "Zwrot towaru w ciągu trzydziestu dni", 1f);
        chunk("b", "spc_1", 2, "PUBLISHED", "Zwrot towaru dla klientów VIP", 0.9f);
        chunk("c", "spc_2", 0, "PUBLISHED", "Regulamin sklepu i zwrot", 0.8f);
        chunk("d", "spc_1", 1, "RECALLED", "Zwrot towaru w ciągu czternastu dni", 1f);
        var search = new JdbcChunkSearch(jdbc);
        float[] query = new float[1024];
        query[0] = 1f;

        var dense = search.dense("acme", Map.of("spc_1", 1, "spc_2", 3), query, 10);
        var sparse = search.sparse("acme", Map.of("spc_1", 2), "zwrot towaru", 10);

        assertThat(dense).extracting(h -> h.chunkId()).containsExactly("a", "c");
        assertThat(sparse).extracting(h -> h.chunkId()).containsExactlyInAnyOrder("a", "b");
        assertThat(search.publishedChunks("acme", "doc_d", null)).isEmpty();
        assertThat(search.dense("acme", Map.of("spc_1", 1, "spc_2", 3), List.of("ver_c"), query, 10))
                .extracting(h -> h.chunkId()).containsExactly("c");
        assertThat(search.sparse("acme", Map.of("spc_1", 2), List.of("ver_b"), "zwrot towaru", 10))
                .extracting(h -> h.chunkId()).containsExactly("b");
    }

    @Test
    void storesGrantsAndContainmentState() {
        var grants = new JdbcGrantRepository(jdbc);
        Grant grant = Grant.request("grt_1", "acme", "support-bot", Set.of("spc_1", "spc_2"), Set.of("support"), 2,
                Anonymization.MASKED, Set.of("bielik-11b"), 8, NOW.plusSeconds(86_400), "s1", NOW);
        grants.save(grant);
        grants.save(grant.approve("s2", NOW));

        Grant loaded = grants.findByAgent("acme", "support-bot").getFirst();
        assertThat(loaded.spaceIds()).containsExactlyInAnyOrder("spc_1", "spc_2");
        assertThat(loaded.approvals()).containsExactly("s2");
        assertThat(loaded.status()).isEqualTo(GrantStatus.PENDING);

        Grant suspended = grant.approve("s2", NOW).approve("s3", NOW).suspend("ack", NOW.plusSeconds(60));
        grants.save(suspended);
        grants.save(grant.approve("s2", NOW).approve("s3", NOW));
        assertThat(grants.findGrant("acme", "grt_1").orElseThrow().status())
                .as("an older state arriving late does not win").isEqualTo(GrantStatus.SUSPENDED);

        var containment = new JdbcContainmentStore(jdbc);
        containment.setFrozen("acme", "spc_1", true, "leak", NOW);
        containment.setFrozen("acme", "spc_1", true, "again", NOW);
        containment.markRecalled("acme", "rcl_1", List.of("ver_1", "chk_9"), NOW);
        assertThat(containment.frozenSpaces("acme", List.of("spc_1", "spc_2"))).containsExactly("spc_1");
        assertThat(containment.recalled("acme", List.of("ver_1", "ver_2"))).containsExactly("ver_1");
        containment.setFrozen("acme", "spc_1", false, "resolved", NOW);
        assertThat(containment.frozenSpaces("acme", List.of("spc_1"))).isEmpty();
    }
}
