package io.github.muszkarol.recanta.access.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.access.application.port.AccessState.PublishedDocument;
import io.github.muszkarol.recanta.access.domain.GrantView;
import java.time.Instant;
import java.util.List;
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

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class AccessStatePersistenceIT {

    static final Instant T0 = Instant.parse("2026-12-11T09:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcAccessState state;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        state = new JdbcAccessState(JdbcClient.create(ds));
    }

    static GrantView grant(String status, Instant updatedAt) {
        return new GrantView("grt_1", "acme", "bot", Set.of("spc_1", "spc_2"), Set.of("support"), 2, "MASKED",
                Set.of("bielik-11b"), 8, T0.plusSeconds(86_400), status, null, updatedAt);
    }

    @Test
    void aStaleGrantStateNeverWins() {
        state.saveGrant(grant("ACTIVE", T0));
        state.saveGrant(grant("SUSPENDED", T0.plusSeconds(10)));
        state.saveGrant(grant("ACTIVE", T0.plusSeconds(5)));

        assertThat(state.grants("acme", "bot")).singleElement().satisfies(g -> {
            assertThat(g.status()).isEqualTo("SUSPENDED");
            assertThat(g.spaceIds()).containsExactlyInAnyOrder("spc_1", "spc_2");
            assertThat(g.allowedModels()).containsExactly("bielik-11b");
        });
        assertThat(state.grants("other", "bot")).isEmpty();
    }

    @Test
    void keepsAgentsFrozenSpacesAndDocuments() {
        state.saveAgent("acme", "bot", "SUSPENDED", 2);
        state.saveAgent("acme", "bot", "ACTIVE", 1);
        assertThat(state.agentStatus("acme", "bot")).contains("SUSPENDED");

        state.setFrozen("acme", "spc_1", true, "leak", T0);
        state.setFrozen("acme", "spc_1", true, "again", T0);
        assertThat(state.frozenSpaces("acme", List.of("spc_1", "spc_2"))).containsExactly("spc_1");
        state.setFrozen("acme", "spc_1", false, "ok", T0);
        assertThat(state.frozenSpaces("acme", List.of("spc_1"))).isEmpty();

        state.saveDocument(new PublishedDocument("acme", "doc_1", "spc_1", "ver_2", 2, T0.plusSeconds(60)));
        state.saveDocument(new PublishedDocument("acme", "doc_1", "spc_1", "ver_1", 1, T0));
        assertThat(state.document("acme", "doc_1")).hasValueSatisfying(d -> {
            assertThat(d.versionId()).isEqualTo("ver_2");
            assertThat(d.classification()).isEqualTo(2);
        });
    }
}
