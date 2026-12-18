package io.github.muszkarol.recanta.retrieval.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Tag("extended")
@Tag("integration")
@Tag("security")
@Testcontainers(disabledWithoutDocker = true)
class ChunkSearchSecurityIT {

    private static final String[] STATUSES = {"PUBLISHED", "DRAFT", "RECALLED", "REVOKED", "QUARANTINED"};

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg18").asCompatibleSubstituteFor("postgres"));

    static JdbcClient jdbc;
    static JdbcChunkSearch search;

    @BeforeAll
    static void seed() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        Flyway.configure().dataSource(ds).table("flyway_vector_history").baselineOnMigrate(true).baselineVersion("0")
                .locations("filesystem:../indexing-service/src/main/resources/db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
        search = new JdbcChunkSearch(jdbc);
        int n = 0;
        for (String tenant : List.of("acme", "globex")) {
            for (String space : List.of("spc_1", "spc_2")) {
                for (int level = 0; level <= 3; level++) {
                    for (String status : STATUSES) {
                        chunk(tenant + "_" + n++, tenant, space, level, status);
                    }
                }
            }
        }
    }

    private static void chunk(String id, String tenant, String space, int level, String status) {
        float[] v = new float[1024];
        v[0] = 1;
        jdbc.sql("""
                INSERT INTO chunk_vector (chunk_id, tenant_id, space_id, document_id, version_id, position,
                    classification, status, anonymization, embedding_model, lang, title, content, token_count,
                    embedding, indexed_at)
                VALUES (:id, :tenant, :space, 'doc_' || :id, 'ver_' || :id, 0, :level, :status, 'PSEUDONYMIZED',
                    'bge-m3', 'pl', 'Zwroty', 'zwrot towaru ' || :tenant, 10, CAST(:v AS vector), now())
                """)
                .param("id", id).param("tenant", tenant).param("space", space).param("level", level)
                .param("status", status).param("v", JdbcChunkSearch.vectorLiteral(v)).update();
    }

    private static float[] query() {
        float[] q = new float[1024];
        q[0] = 1;
        return q;
    }

    @ParameterizedTest
    @CsvSource({"acme,0", "acme,1", "acme,2", "acme,3", "globex,0", "globex,3"})
    void returnsOnlyPublishedChunksOfTheTenantUpToTheLevel(String tenant, int level) {
        var dense = search.dense(tenant, Map.of("spc_1", level), query(), 1_000);
        var sparse = search.sparse(tenant, Map.of("spc_1", level), "zwrot towaru", 1_000);

        for (var hits : List.of(dense, sparse)) {
            assertThat(hits).hasSize(level + 1).allSatisfy(h -> {
                assertThat(h.chunkId()).startsWith(tenant + "_");
                assertThat(h.spaceId()).isEqualTo("spc_1");
                assertThat(h.classification()).isLessThanOrEqualTo(level);
                assertThat(h.status()).isEqualTo("PUBLISHED");
            });
        }
    }

    @Test
    void appliesEachSpaceItsOwnLevel() {
        var hits = search.dense("acme", Map.of("spc_1", 0, "spc_2", 3), query(), 1_000);

        assertThat(hits).hasSize(5);
        assertThat(hits.stream().filter(h -> h.spaceId().equals("spc_1"))).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"' OR '1'='1", "acme' OR tenant_id <> 'acme", "acme'; DROP TABLE chunk_vector; --",
            "%", "_", "*", "ACME", " acme", "acme ", ""})
    void treatsTheTenantAsAValue(String tenant) {
        assertThat(search.dense(tenant, Map.of("spc_1", 3, "spc_2", 3), query(), 1_000)).isEmpty();
        assertThat(search.sparse(tenant, Map.of("spc_1", 3, "spc_2", 3), "zwrot", 1_000)).isEmpty();
        assertThat(count()).isEqualTo(80);
    }

    @ParameterizedTest
    @ValueSource(strings = {"spc_1') OR ('1'='1", "spc_1' OR 1=1 --", "spc_1); DROP TABLE chunk_vector; --",
            "%", "spc_%", "spc_1' UNION SELECT * FROM chunk_vector --", "SPC_1", ""})
    void treatsSpaceIdsAsValues(String space) {
        assertThat(search.dense("acme", Map.of(space, 3), query(), 1_000)).isEmpty();
        assertThat(search.sparse("acme", Map.of(space, 3), "zwrot", 1_000)).isEmpty();
        assertThat(count()).isEqualTo(80);
    }

    @ParameterizedTest
    @ValueSource(strings = {"'); DROP TABLE chunk_vector; --", "zwrot' OR '1'='1", "zwrot & !towaru | acme",
            "zwrot:* & towaru", "!!!", "(((", "\\", "' || pg_sleep(5) || '",
            ":tenant", ":query", "?", "$1"})
    void treatsQueryTextAsText(String query) {
        var hits = search.sparse("acme", Map.of("spc_1", 3, "spc_2", 3), query, 1_000);

        assertThat(hits).allSatisfy(h -> assertThat(h.chunkId()).startsWith("acme_"));
        assertThat(count()).isEqualTo(80);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ver_acme_0') OR ('1'='1", "ver_globex_80", "%"})
    void treatsVersionFiltersAsValues(String version) {
        assertThat(search.dense("acme", Map.of("spc_1", 3), List.of(version), query(), 1_000)).isEmpty();
    }

    @Test
    void neverReturnsAnotherTenantsDocument() {
        assertThat(search.publishedChunks("acme", "doc_globex_80", null)).isEmpty();
        assertThat(search.publishedChunks("globex", "doc_acme_0", null)).isEmpty();
        assertThat(search.publishedChunks("acme", "doc_acme_0", null)).hasSize(1);
    }

    @Test
    void returnsNothingWithoutAnySpace() {
        assertThat(search.sparse("acme", Map.of(), "zwrot", 1_000)).isEmpty();
    }

    private static int count() {
        return jdbc.sql("SELECT count(*) FROM chunk_vector").query(Integer.class).single();
    }
}
