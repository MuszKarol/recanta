package io.github.muszkarol.recanta.revocations.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class FeedProjectorTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    final InMemoryFeedStore store = new InMemoryFeedStore();
    final JsonMapper json = JsonMapper.builder().build();
    final FeedProjector projector = new FeedProjector(store, store, json, Clock.fixed(T0, ZoneOffset.UTC));

    static AgentChanged agent(String status, @Nullable String url, long version) {
        return new AgentChanged("acme", "support-bot", "Support bot", "anna", List.of("support"), status, url,
                version, T0);
    }

    static RevocationIssued revocation(String id) {
        return new RevocationIssued("acme", id, "rcl_1", "support-bot", RecallType.ERROR, Severity.HIGH, "doc_1",
                List.of("ver_1"), List.of("chk_1", "chk_2"), "ver_2", T0, T0.plusSeconds(3600));
    }

    @Test
    void queuesOneSignedPayloadPerRevocation() {
        projector.on(agent("ACTIVE", "https://bot.example.com/hook", 1));

        assertThat(projector.on(revocation("rev_1"))).isTrue();
        assertThat(projector.on(revocation("rev_1"))).isFalse();

        Delivery d = store.deliveries.values().iterator().next();
        assertThat(d.status()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(d.nextAttemptAt()).isEqualTo(T0);
        JsonNode body = json.readTree(d.payload());
        assertThat(body.get("event").asString()).isEqualTo("revocation.issued");
        assertThat(body.get("deliveryId").asString()).isEqualTo(d.deliveryId());
        assertThat(body.at("/revocation/chunkIds/1").asString()).isEqualTo("chk_2");
    }

    @Test
    void skipsAgentsWithoutAnActiveWebhook() {
        assertThat(projector.on(revocation("rev_0"))).isFalse();

        projector.on(agent("ACTIVE", null, 1));
        assertThat(projector.on(revocation("rev_1"))).isFalse();

        projector.on(agent("SUSPENDED", "https://bot.example.com/hook", 2));
        assertThat(projector.on(revocation("rev_2"))).isFalse();
        assertThat(store.deliveries).isEmpty();
    }

    @Test
    void ignoresStaleAgentVersions() {
        projector.on(agent("ACTIVE", "https://bot.example.com/hook", 3));
        projector.on(agent("SUSPENDED", null, 2));

        assertThat(projector.on(revocation("rev_1"))).isTrue();
    }

    @Test
    void anAckStopsRetries() {
        projector.on(agent("ACTIVE", "https://bot.example.com/hook", 1));
        projector.on(revocation("rev_1"));

        projector.on(new RevocationAcked("acme", "rev_1", "support-bot", 2, T0.plusSeconds(5)));

        assertThat(store.deliveries.values()).singleElement()
                .satisfies(d -> assertThat(d.status()).isEqualTo(DeliveryStatus.ACKED));
        assertThat(store.claimDue(T0.plusSeconds(60), java.time.Duration.ofMinutes(1), 10)).isEmpty();
    }
}
