package io.github.muszkarol.recanta.revocations.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.revocations.domain.Endpoint;
import io.github.muszkarol.recanta.revocations.domain.FeedException;
import io.github.muszkarol.recanta.revocations.domain.SecretCipher;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WebhookSecretsTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    final InMemoryFeedStore store = new InMemoryFeedStore();
    final List<AuditEvent> audited = new ArrayList<>();
    final WebhookSecrets secrets = new WebhookSecrets(store, store, new SecretCipher(new byte[32]), audited::add,
            Clock.fixed(T0, ZoneOffset.UTC), Duration.ofHours(24));

    static CallerContext caller(String... scopes) {
        return new CallerContext("acme", "anna", null, "console", null, null, null, Set.of(scopes));
    }

    @Test
    void issuesASealedSecretOnce() {
        store.upsertIfNewer(new Endpoint("acme", "support-bot", null, true, 1));

        var issued = secrets.rotate(caller("agents:write"), "support-bot");

        assertThat(issued.secret()).startsWith("whsec_").hasSize(6 + 43);
        assertThat(issued.previousValidUntil()).isEqualTo(T0.plus(Duration.ofHours(24)));
        assertThat(store.secrets).singleElement()
                .satisfies(s -> assertThat(new String(s.sealed())).doesNotContain(issued.secret().substring(6)));
        assertThat(audited).extracting(AuditEvent::action).containsExactly("webhook.secret_rotated");
    }

    @Test
    void needsTheWriteScopeAndAKnownAgent() {
        assertThatThrownBy(() -> secrets.rotate(caller("agents:read"), "support-bot"))
                .isInstanceOfSatisfying(FeedException.class,
                        e -> assertThat(e.code()).isEqualTo(FeedException.Code.FORBIDDEN));
        assertThatThrownBy(() -> secrets.rotate(caller("agents:write"), "ghost"))
                .isInstanceOfSatisfying(FeedException.class,
                        e -> assertThat(e.code()).isEqualTo(FeedException.Code.NOT_FOUND));
    }

    @Test
    void agentsReadTheirOwnDeliveriesOnly() {
        var queries = new DeliveryQueries(store, 10);
        var bot = new CallerContext("acme", "svc-1", null, "support-bot", null, null, null, Set.of());

        assertThat(queries.recent(bot, "support-bot")).isEmpty();
        assertThatThrownBy(() -> queries.recent(bot, "other-bot")).isInstanceOf(FeedException.class);
    }
}
