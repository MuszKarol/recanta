package io.github.muszkarol.recanta.revocations.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationDeliveryFailed;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import io.github.muszkarol.recanta.revocations.domain.SecretCipher;
import io.github.muszkarol.recanta.revocations.domain.WebhookSignature;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

class WebhookDispatcherTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    static final class MutableClock extends Clock {
        Instant now = T0;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    record Sent(URI url, Map<String, String> headers, String body) {}

    final InMemoryFeedStore store = new InMemoryFeedStore();
    final SecretCipher cipher = new SecretCipher(new byte[32]);
    final MutableClock clock = new MutableClock();
    final List<Sent> sent = new ArrayList<>();
    final Deque<FeedPorts.WebhookTransport.Response> responses = new ArrayDeque<>();
    final List<EventEnvelope<?>> published = new ArrayList<>();
    final List<AuditEvent> audited = new ArrayList<>();
    final WebhookSecrets secrets = new WebhookSecrets(store, store, cipher, audited::add, clock, Duration.ofHours(24));
    final WebhookDispatcher dispatcher = new WebhookDispatcher(store, store, cipher, (url, headers, body) -> {
        sent.add(new Sent(url, headers, body));
        return responses.isEmpty() ? new FeedPorts.WebhookTransport.Response(204, null) : responses.pop();
    }, new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(5), 3), (topic, e) -> published.add(e),
            audited::add, TransactionOperations.withoutTransaction(), clock, Duration.ofMinutes(1), 10);

    final CallerContext anna = new CallerContext("acme", "anna", null, "console", null, null, null,
            Set.of("agents:write"));
    String secret;

    @BeforeEach
    void queueOneRevocation() {
        var projector = new FeedProjector(store, store, JsonMapper.builder().build(), clock);
        projector.on(new AgentChanged("acme", "support-bot", "Support bot", "anna", List.of(), "ACTIVE",
                "https://bot.example.com/hook", 1, T0));
        secret = secrets.rotate(anna, "support-bot").secret();
        projector.on(FeedProjectorTest.revocation("rev_1"));
    }

    @Test
    void signsAndDeliversDueWebhooks() throws Exception {
        assertThat(dispatcher.dispatchDue()).isEqualTo(1);

        Sent s = sent.getFirst();
        assertThat(s.url()).hasToString("https://bot.example.com/hook");
        assertThat(s.headers()).containsEntry("Recanta-Event", "revocation.issued").containsEntry("Recanta-Attempt",
                "1");
        assertThat(s.headers().get(WebhookSignature.HEADER))
                .isEqualTo("t=" + T0.getEpochSecond() + ",v1=" + hmac(secret, T0.getEpochSecond() + "." + s.body()));
        assertThat(delivery().status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(dispatcher.dispatchDue()).isZero();
    }

    @Test
    void signsWithASecretSealedUnderTheLegacyFormatAndMovesItToTheCurrentOne() throws Exception {
        var stored = store.secrets.getFirst();
        byte[] legacy = cipher.encrypt(secret.getBytes(StandardCharsets.UTF_8),
                WebhookDispatcher.legacyAad("acme", "support-bot"));
        store.reseal("acme", "support-bot", stored.createdAt(), legacy);

        dispatcher.dispatchDue();

        Sent s = sent.getFirst();
        assertThat(s.headers().get(WebhookSignature.HEADER))
                .isEqualTo("t=" + T0.getEpochSecond() + ",v1=" + hmac(secret, T0.getEpochSecond() + "." + s.body()));
        byte[] resealed = store.secrets.getFirst().sealed();
        assertThat(resealed).isNotEqualTo(legacy);
        assertThat(cipher.decrypt(resealed, WebhookDispatcher.aad("acme", "support-bot")))
                .asString(StandardCharsets.UTF_8).isEqualTo(secret);
    }

    @Test
    void keepsAmbiguousTenantAndAgentPairsApart() {
        assertThat(WebhookDispatcher.aad("a/b", "c")).isNotEqualTo(WebhookDispatcher.aad("a", "b/c"));
        assertThat(WebhookDispatcher.legacyAad("a/b", "c")).isEqualTo(WebhookDispatcher.legacyAad("a", "b/c"));
    }

    @Test
    void retriesWithBackoffThenEscalates() {
        responses.add(new FeedPorts.WebhookTransport.Response(503, null));
        responses.add(new FeedPorts.WebhookTransport.Response(null, "ConnectException: refused"));
        responses.add(new FeedPorts.WebhookTransport.Response(500, null));

        dispatcher.dispatchDue();
        assertThat(delivery().nextAttemptAt()).isEqualTo(T0.plusSeconds(30));
        assertThat(dispatcher.dispatchDue()).isZero();

        clock.now = T0.plusSeconds(30);
        dispatcher.dispatchDue();
        clock.now = T0.plusSeconds(90);
        dispatcher.dispatchDue();

        assertThat(delivery().status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(sent).extracting(s -> s.headers().get("Recanta-Attempt")).containsExactly("1", "2", "3");
        assertThat(published).singleElement().satisfies(e -> assertThat(e.payload())
                .isEqualTo(new RevocationDeliveryFailed("acme", "rev_1", "support-bot", 3, "HTTP 500", clock.now)));
        assertThat(audited).extracting(AuditEvent::action).contains("revocation.webhook_failed");
    }

    @Test
    void signsWithBothSecretsDuringRotation() throws Exception {
        String old = secret;
        clock.now = T0.plusSeconds(10);
        String fresh = secrets.rotate(anna, "support-bot").secret();

        dispatcher.dispatchDue();

        String header = sent.getFirst().headers().get(WebhookSignature.HEADER);
        String signed = clock.now.getEpochSecond() + "." + sent.getFirst().body();
        assertThat(header).contains("v1=" + hmac(fresh, signed)).contains("v1=" + hmac(old, signed));
    }

    @Test
    void anAckDuringAnAttemptWins() {
        var acking = new WebhookDispatcher(store, store, cipher, (url, headers, body) -> {
            store.markAcked("acme", "rev_1", "support-bot", clock.now);
            return new FeedPorts.WebhookTransport.Response(500, null);
        }, new RetryPolicy(Duration.ofSeconds(1), Duration.ofSeconds(1), 1), (topic, e) -> published.add(e),
                audited::add, TransactionOperations.withoutTransaction(), clock, Duration.ofMinutes(1), 10);

        acking.dispatchDue();

        assertThat(delivery().status()).isEqualTo(DeliveryStatus.ACKED);
        assertThat(published).isEmpty();
    }

    @Test
    void waitsForASecret() {
        store.secrets.clear();

        dispatcher.dispatchDue();

        assertThat(sent).isEmpty();
        assertThat(delivery().lastError()).startsWith("No signing secret");
        assertThat(delivery().status()).isEqualTo(DeliveryStatus.PENDING);
    }

    Delivery delivery() {
        return store.deliveries.values().iterator().next();
    }

    static String hmac(String secret, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
