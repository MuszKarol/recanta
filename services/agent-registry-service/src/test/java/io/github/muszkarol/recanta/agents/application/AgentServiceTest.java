package io.github.muszkarol.recanta.agents.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.agents.domain.AgentException;
import io.github.muszkarol.recanta.agents.domain.AgentStatus;
import io.github.muszkarol.recanta.agents.domain.WebhookPolicy;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AgentServiceTest {

    static final CallerContext STEWARD = new CallerContext("acme", "anna", null, "console", null, null, null,
            Set.of(AgentService.READ_SCOPE, AgentService.WRITE_SCOPE));
    static final CallerContext BOT = new CallerContext("acme", "svc-1", null, "support-bot", null, null, null,
            Set.of("knowledge:search"));

    final InMemoryAgentStore store = new InMemoryAgentStore();
    final List<EventEnvelope<?>> events = new ArrayList<>();
    final List<AuditEvent> audit = new ArrayList<>();
    final AgentService service = new AgentService(store,
            new WebhookPolicy(List.of(".agents.example.com"), List.of()),
            (topic, e) -> {
                assertThat(topic).isEqualTo(Topics.AGENT_CHANGED);
                events.add(e);
            }, audit::add, Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC));

    AgentService.Registration bot() {
        return new AgentService.Registration("support-bot", "Support bot", null, List.of("support"),
                "https://bot.agents.example.com/recanta");
    }

    @Test
    void registrationMakesTheCallerOwnerAndPublishesTheAgent() {
        var agent = service.register(STEWARD, bot());

        assertThat(agent.ownerId()).isEqualTo("anna");
        var changed = (AgentChanged) events.getFirst().payload();
        assertThat(changed.webhookUrl()).isEqualTo("https://bot.agents.example.com/recanta");
        assertThat(changed.status()).isEqualTo("ACTIVE");
        assertThat(audit).extracting(AuditEvent::action).containsExactly("agent.registered");
    }

    @Test
    void duplicateIdsAreRejected() {
        service.register(STEWARD, bot());

        assertThatThrownBy(() -> service.register(STEWARD, bot())).isInstanceOfSatisfying(AgentException.class,
                e -> assertThat(e.code()).isEqualTo(AgentException.Code.CONFLICT));
    }

    @Test
    void updatesCheckTheExpectedVersionAndRecordWebhookChanges() {
        service.register(STEWARD, bot());

        assertThatThrownBy(() -> service.update(STEWARD, "support-bot",
                new AgentService.Changes("Bot", "anna", List.of(), null, 7L)))
                .isInstanceOfSatisfying(AgentException.class,
                        e -> assertThat(e.code()).isEqualTo(AgentException.Code.CONFLICT));
        var updated = service.update(STEWARD, "support-bot",
                new AgentService.Changes("Bot", "olga", List.of("faq"), null, 1L));

        assertThat(updated.webhookUrl()).isNull();
        assertThat(updated.version()).isEqualTo(2);
        assertThat(audit.getLast().attributes()).containsEntry("webhookChanged", "true")
                .containsEntry("previousOwner", "anna");
    }

    @Test
    void suspensionNeedsAReason() {
        service.register(STEWARD, bot());

        assertThatThrownBy(() -> service.changeStatus(STEWARD, "support-bot", AgentStatus.SUSPENDED, " "))
                .isInstanceOf(AgentException.class);
        var suspended = service.changeStatus(STEWARD, "support-bot", AgentStatus.SUSPENDED, "Missed revocation");

        assertThat(suspended.status()).isEqualTo(AgentStatus.SUSPENDED);
        assertThat(((AgentChanged) events.getLast().payload()).status()).isEqualTo("SUSPENDED");
    }

    @Test
    void agentsReadOnlyThemselvesWithoutTheReadScope() {
        service.register(STEWARD, bot());
        service.register(STEWARD, new AgentService.Registration("other-bot", "Other", null, List.of(), null));

        assertThat(service.get(BOT, "support-bot").agentId()).isEqualTo("support-bot");
        assertThatThrownBy(() -> service.get(BOT, "other-bot")).isInstanceOfSatisfying(AgentException.class,
                e -> assertThat(e.code()).isEqualTo(AgentException.Code.FORBIDDEN));
        assertThatThrownBy(() -> service.register(BOT, bot())).isInstanceOf(AgentException.class);
    }

    @Test
    void webhookUrlsGoThroughThePolicy() {
        var registration = new AgentService.Registration("x-bot", "X", null, List.of(), "https://evil.example/h");

        assertThatThrownBy(() -> service.register(STEWARD, registration)).isInstanceOf(AgentException.class);
        assertThat(events).isEmpty();
    }
}
