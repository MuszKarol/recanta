package io.github.muszkarol.recanta.grants.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.grants.domain.Anonymization;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import io.github.muszkarol.recanta.grants.domain.RegisteredAgent;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class GrantPersistenceIT {

    static final Instant T0 = Instant.parse("2026-12-11T09:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcGrantStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        store = new JdbcGrantStore(JdbcClient.create(ds));
    }

    static Grant pending(String id, String tenant, Duration validity) {
        return Grant.request(id, tenant, "support-bot", Set.of("spc_b", "spc_a"), Set.of("customer-support"), 2,
                Anonymization.PSEUDONYMIZED, Set.of("bielik-11b"), 8, T0.plus(validity), "steward-1", T0);
    }

    @Test
    void storesTheLifecycleAndARenewal() {
        Grant active = pending("grt_p1", "acme", Duration.ofDays(30)).approve("steward-2", T0).approve("owner-1", T0);
        store.save(pending("grt_p1", "acme", Duration.ofDays(30)));
        store.save(active);
        Grant renewal = active.renewal("grt_p2", T0.plus(Duration.ofDays(90)), "steward-2", T0);
        store.save(renewal);

        Grant loaded = store.find("acme", "grt_p1").orElseThrow();
        assertThat(loaded).isEqualTo(active);
        assertThat(store.find("other", "grt_p1")).isEmpty();
        assertThat(store.find("acme", "grt_p2").orElseThrow().renewalOf()).isEqualTo("grt_p1");
        assertThat(store.findByAgent("acme", "support-bot")).extracting(Grant::id).contains("grt_p1", "grt_p2");
        assertThat(store.list("acme", GrantStatus.PENDING, 10)).extracting(Grant::id).contains("grt_p2")
                .doesNotContain("grt_p1");
    }

    @Test
    void theDatabaseRefusesASelfApproval() {
        Grant grant = pending("grt_p3", "acme", Duration.ofDays(1));
        Grant forged = new Grant(grant.id(), grant.tenantId(), grant.agentId(), grant.spaceIds(), grant.purposes(),
                grant.maxLevel(), grant.anonymization(), grant.allowedModels(), grant.maxChunks(), grant.expiresAt(),
                GrantStatus.ACTIVE, "steward-1", List.of("steward-1"), null, null, T0, T0);

        assertThatThrownBy(() -> store.save(forged)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findsOpenGrantsPastTheirExpiry() {
        store.save(pending("grt_e1", "beta", Duration.ofHours(1)));
        store.save(pending("grt_e2", "beta", Duration.ofDays(10)));
        store.save(pending("grt_e3", "beta", Duration.ofHours(2)).revoke("no", T0));

        assertThat(store.expired(T0.plus(Duration.ofDays(1)), 10)).extracting(Grant::id).contains("grt_e1")
                .doesNotContain("grt_e2", "grt_e3");
    }

    @Test
    void keepsOnlyTheNewestAgentVersion() {
        assertThat(store.saveIfNewer(RegisteredAgent.of("acme", "bot", "o", List.of("p"), "ACTIVE", 2))).isTrue();
        assertThat(store.saveIfNewer(RegisteredAgent.of("acme", "bot", "o", List.of("p"), "RETIRED", 1))).isFalse();
        assertThat(store.saveIfNewer(RegisteredAgent.of("acme", "bot", "o", List.of("p", "q"), "SUSPENDED", 3)))
                .isTrue();

        RegisteredAgent agent = store.agent("acme", "bot").orElseThrow();
        assertThat(agent.status()).isEqualTo("SUSPENDED");
        assertThat(agent.purposes()).containsExactlyInAnyOrder("p", "q");
    }
}
