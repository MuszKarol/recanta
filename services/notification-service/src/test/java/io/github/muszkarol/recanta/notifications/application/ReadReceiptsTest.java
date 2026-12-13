package io.github.muszkarol.recanta.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.contracts.events.NotificationRead;
import io.github.muszkarol.recanta.contracts.events.NotificationRequested;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.notifications.domain.ReadLinks;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReadReceiptsTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    final InMemoryNotificationStore store = new InMemoryNotificationStore();
    final ReadLinks links = new ReadLinks("k".repeat(32), "https://r.test");
    final List<EventEnvelope<?>> published = new ArrayList<>();
    final List<AuditEvent> audit = new ArrayList<>();
    final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    final ReadReceipts reads = new ReadReceipts(store, store, links, (t, e) -> published.add(e), audit::add, clock);

    static String token(String link) {
        return link.substring(link.indexOf("token=") + 6);
    }

    @Test
    void confirmsOnceAndPublishesRead() {
        new RequestIntake(store, clock).on(new NotificationRequested("acme", "ntf_1", "rcl_1", "anna",
                NotificationKind.INITIAL, RecallType.ERROR, Severity.LOW, Map.of(), T0));
        String token = token(links.link("ntf_1"));

        assertThat(reads.confirm("ntf_1", token)).isTrue();
        assertThat(reads.confirm("ntf_1", token)).isTrue();

        assertThat(published).singleElement().extracting(EventEnvelope::payload).isEqualTo(
                new NotificationRead("acme", "ntf_1", "rcl_1", "anna", T0));
        assertThat(audit).singleElement().satisfies(a -> {
            assertThat(a.actorId()).isEqualTo("anna");
            assertThat(a.action()).isEqualTo("notification.read");
        });
    }

    @Test
    void revealsNothingForWrongTokensOrUnknownNotifications() {
        assertThat(reads.confirm("ntf_1", token(links.link("ntf_2")))).isFalse();
        assertThat(reads.confirm("ntf_9", token(links.link("ntf_9")))).isFalse();
        assertThat(published).isEmpty();
    }
}
