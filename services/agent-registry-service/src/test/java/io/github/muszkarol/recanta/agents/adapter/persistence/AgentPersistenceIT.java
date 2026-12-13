package io.github.muszkarol.recanta.agents.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.agents.domain.Agent;
import io.github.muszkarol.recanta.agents.domain.AgentStatus;
import java.net.URI;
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
class AgentPersistenceIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcAgentStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        store = new JdbcAgentStore(JdbcClient.create(ds));
    }

    @Test
    void roundTripsAndGuardsVersions() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        Agent agent = Agent.register("acme", "support-bot", "Support bot", "anna", List.of("support", "faq"),
                URI.create("https://bot.agents.example.com/hook"), t0);
        store.insert(agent);
        store.insert(Agent.register("other", "support-bot", "Other tenant", "olga", List.of(), null, t0));

        Agent suspended = agent.withStatus(AgentStatus.SUSPENDED, t0.plusSeconds(5));
        assertThat(store.update(suspended)).isTrue();
        assertThat(store.update(suspended)).isFalse();

        assertThat(store.find("acme", "support-bot")).contains(suspended);
        assertThat(store.list("acme", AgentStatus.SUSPENDED, "anna")).containsExactly(suspended);
        assertThat(store.list("acme", AgentStatus.ACTIVE, null)).isEmpty();
    }
}
