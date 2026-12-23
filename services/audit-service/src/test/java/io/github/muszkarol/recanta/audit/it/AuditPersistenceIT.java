package io.github.muszkarol.recanta.audit.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.audit.log.AuditAnchoring;
import io.github.muszkarol.recanta.audit.log.AuditEntry;
import io.github.muszkarol.recanta.audit.log.AuditLog;
import io.github.muszkarol.recanta.audit.log.AuditVerifier;
import io.github.muszkarol.recanta.audit.log.JdbcAuditStore;
import io.github.muszkarol.recanta.audit.query.AuditFilter;
import io.github.muszkarol.recanta.commons.schedule.PostgresClusterLock;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class AuditPersistenceIT {

    static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static PGSimpleDataSource dataSource;
    static JdbcClient jdbc;
    static TransactionTemplate tx;

    @BeforeAll
    static void migrate() {
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/commons", "classpath:db/migration").load()
                .migrate();
        jdbc = JdbcClient.create(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void chainSearchAndAnchorsSurviveTheRoundTrip() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        JsonMapper json = JsonMapper.builder().build();
        var store = new JdbcAuditStore(jdbc, json, clock);
        var log = new AuditLog(store, clock);
        var storage = new InMemoryObjectStorage();
        tx.executeWithoutResult(s -> {
            log.append(entry("evt_it_1", "anna", "grant.requested", Map.of("agentId", "support-bot")));
            log.append(entry("evt_it_2", "dana", "grant.approved", Map.of()));
            log.append(entry("evt_it_3", "dana", "recall.opened", Map.of("100%_sure", "yes")));
        });

        assertThat(store.search("acme", new AuditFilter(null, "grant.", null, null, null, null, null, null), 10))
                .extracting(e -> e.entry().eventId()).containsExactly("evt_it_2", "evt_it_1");
        assertThat(store.search("acme", new AuditFilter("dana", null, null, null, null, null, null, 3L), 10))
                .extracting(e -> e.entry().eventId()).containsExactly("evt_it_2");
        assertThat(store.search("acme", new AuditFilter(null, "grant_", null, null, null, null, null, null), 10))
                .isEmpty();
        assertThat(store.contains("acme", "evt_it_3")).isTrue();

        new AuditAnchoring(store, storage, "recanta-audit-archive", 100, json, clock,
                new PostgresClusterLock(dataSource)).anchorAll();
        AuditVerifier.Result result = new AuditVerifier(store, storage, json).verify("acme");
        assertThat(result.intact()).isTrue();
        assertThat(result.checked()).isEqualTo(3);
        assertThat(result.anchorsChecked()).isEqualTo(1);
    }

    @Test
    void entriesCannotBeChangedOrRemoved() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var store = new JdbcAuditStore(jdbc, JsonMapper.builder().build(), clock);
        tx.executeWithoutResult(s -> new AuditLog(store, clock).append(new AuditEntry("other", "evt_it_9", NOW,
                "catalog-service", "USER", "anna", "document.approved", "document", "doc_1", null, null,
                Map.of())));

        assertThatThrownBy(() -> jdbc.sql("UPDATE audit_entry SET actor_id = 'x' WHERE tenant_id = 'other'").update())
                .hasMessageContaining("cannot be changed");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM audit_entry WHERE tenant_id = 'other'").update())
                .hasMessageContaining("cannot be changed");
    }

    private static AuditEntry entry(String id, String actor, String action, Map<String, String> attributes) {
        return new AuditEntry("acme", id, NOW, "grant-service", "USER", actor, action, "grant", "grt_1", null,
                null, attributes);
    }
}
