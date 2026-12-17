package io.github.muszkarol.recanta.revocations.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import io.github.muszkarol.recanta.revocations.domain.Endpoint;
import io.github.muszkarol.recanta.revocations.application.FeedPorts;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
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
class FeedPersistenceIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    static JdbcFeedStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        store = new JdbcFeedStore(JdbcClient.create(ds));
    }

    static Delivery delivery(String id, String revocationId) {
        return new Delivery(id, "acme", revocationId, "support-bot", URI.create("https://bot.example.com/hook"),
                "{}", DeliveryStatus.PENDING, 0, T0, null, null, T0, null);
    }

    @Test
    void endpointsKeepTheNewestVersion() {
        store.upsertIfNewer(new Endpoint("acme", "bot-a", URI.create("https://a.example.com"), true, 2));
        store.upsertIfNewer(new Endpoint("acme", "bot-a", null, false, 1));

        assertThat(store.find("acme", "bot-a")).hasValueSatisfying(e -> assertThat(e.receivesWebhooks()).isTrue());
    }

    @Test
    void leasesDueDeliveriesOnceAndRespectsAcks() {
        assertThat(store.insertIfAbsent(delivery("whd_1", "rev_1"))).isTrue();
        assertThat(store.insertIfAbsent(delivery("whd_dup", "rev_1"))).isFalse();
        store.insertIfAbsent(delivery("whd_2", "rev_2"));

        var claimed = store.claimDue(T0, Duration.ofMinutes(1), 10);
        assertThat(claimed).extracting(Delivery::deliveryId).containsExactlyInAnyOrder("whd_1", "whd_2");
        assertThat(store.claimDue(T0.plusSeconds(10), Duration.ofMinutes(1), 10)).isEmpty();

        var retry = new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(5), 5);
        Delivery first = claimed.stream().filter(d -> d.deliveryId().equals("whd_1")).findFirst().orElseThrow();
        assertThat(store.save(first.attemptFailed(503, "HTTP 503", retry, T0))).isTrue();
        assertThat(store.markAcked("acme", "rev_2", "support-bot", T0.plusSeconds(1))).isTrue();
        assertThat(store.save(delivery("whd_2", "rev_2").succeeded(204, T0))).isFalse();

        assertThat(store.claimDue(T0.plusSeconds(31), Duration.ofMinutes(1), 10)).extracting(Delivery::attempts)
                .containsExactly(1);
        assertThat(store.recent("acme", "support-bot", 10)).extracting(Delivery::status)
                .contains(DeliveryStatus.ACKED, DeliveryStatus.PENDING);
    }

    @Test
    void rotatedSecretsExpireAfterTheGracePeriod() {
        store.add("acme", "bot-b", new byte[] {1}, T0);
        store.add("acme", "bot-b", new byte[] {2}, T0.plusSeconds(60));
        store.expireOthers("acme", "bot-b", T0.plusSeconds(60), T0.plusSeconds(3600));

        assertThat(store.valid("acme", "bot-b", T0.plusSeconds(120))).extracting(FeedPorts.StoredSecret::sealed)
                .containsExactly(new byte[] {2}, new byte[] {1});
        assertThat(store.valid("acme", "bot-b", T0.plusSeconds(3600))).extracting(FeedPorts.StoredSecret::sealed)
                .containsExactly(new byte[] {2});
    }

    @Test
    void resealReplacesOnlyTheNamedSecret() {
        store.add("acme", "bot-c", new byte[] {1}, T0);
        store.add("acme", "bot-c", new byte[] {2}, T0.plusSeconds(60));

        store.reseal("acme", "bot-c", T0, new byte[] {9});

        assertThat(store.valid("acme", "bot-c", T0.plusSeconds(120))).extracting(FeedPorts.StoredSecret::sealed)
                .containsExactly(new byte[] {2}, new byte[] {9});
    }
}
