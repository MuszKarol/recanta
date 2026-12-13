package io.github.muszkarol.recanta.notifications.application;

import static io.github.muszkarol.recanta.contracts.model.NotificationChannel.EMAIL;
import static io.github.muszkarol.recanta.contracts.model.NotificationChannel.SLACK;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.contracts.events.NotificationFailed;
import io.github.muszkarol.recanta.contracts.events.NotificationRequested;
import io.github.muszkarol.recanta.contracts.events.NotificationSent;
import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import io.github.muszkarol.recanta.notifications.domain.Message;
import io.github.muszkarol.recanta.notifications.domain.ReadLinks;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateText;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class DispatcherTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    final InMemoryNotificationStore store = new InMemoryNotificationStore();
    final Map<String, Contact> people = new HashMap<>();
    final List<EventEnvelope<?>> published = new ArrayList<>();
    final List<AuditEvent> audit = new ArrayList<>();
    final FakeSender email = new FakeSender(EMAIL);
    final FakeSender slack = new FakeSender(SLACK);
    final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    final ReadLinks links = new ReadLinks("k".repeat(32), "https://recanta.test");

    Dispatcher dispatcher = dispatcher(List.of(SLACK, EMAIL));

    static class FakeSender implements NotificationPorts.ChannelSender {

        final NotificationChannel channel;
        final List<Message> sent = new ArrayList<>();
        RuntimeException failure;

        FakeSender(NotificationChannel channel) {
            this.channel = channel;
        }

        @Override
        public NotificationChannel channel() {
            return channel;
        }

        @Override
        public void send(String tenantId, Contact contact, Message message) {
            if (failure != null) {
                throw failure;
            }
            sent.add(message);
        }
    }

    Dispatcher dispatcher(List<NotificationChannel> order) {
        return new Dispatcher(store, store, store, (tenant, subject) -> Optional.ofNullable(people.get(subject)),
                List.of(email, slack), tenant -> order, links,
                new RetryPolicy(Duration.ofMinutes(1), Duration.ofMinutes(10), 2),
                (topic, event) -> published.add(event), audit::add, TransactionOperations.withoutTransaction(), clock,
                Duration.ofMinutes(1), 10);
    }

    void approvedTemplate() {
        store.save(Template.draft("tpl_1", "acme", RecallType.ERROR, 1,
                new TemplateText("Recall {{recallId}}", "{{reason}}\nConfirm: {{readLink}}"), "stefan", T0)
                .approve("oskar", T0));
    }

    void request(String notificationId, String recipient, NotificationKind kind) {
        new RequestIntake(store, clock).on(new NotificationRequested("acme", notificationId, "rcl_1", recipient, kind,
                RecallType.ERROR, Severity.MEDIUM, Map.of("recallId", "rcl_1", "reason", "Wrong rate"), T0));
    }

    @Test
    void sendsThroughTheFirstChannelAndPublishesSent() {
        approvedTemplate();
        people.put("anna", new Contact("anna@acme.test", "U1", null));
        request("ntf_1", "anna", NotificationKind.INITIAL);

        assertThat(dispatcher.dispatchDue()).isEqualTo(1);

        assertThat(slack.sent).singleElement().satisfies(m -> {
            assertThat(m.subject()).isEqualTo("Recall rcl_1");
            assertThat(m.body()).startsWith("Wrong rate\nConfirm: https://recanta.test/api/notifications/ntf_1/read");
        });
        assertThat(email.sent).isEmpty();
        assertThat(store.only().status()).isEqualTo(DispatchStatus.SENT);
        assertThat(published).singleElement().extracting(EventEnvelope::payload).isInstanceOfSatisfying(
                NotificationSent.class, s -> assertThat(s.channel()).isEqualTo(SLACK));
        assertThat(audit).extracting(AuditEvent::action).containsExactly("notification.sent");
    }

    @Test
    void fallsBackToTheNextChannelInTheSameAttempt() {
        approvedTemplate();
        people.put("anna", new Contact("anna@acme.test", "U1", null));
        slack.failure = new IllegalStateException("channel_not_found");
        request("ntf_1", "anna", NotificationKind.INITIAL);

        dispatcher.dispatchDue();

        assertThat(email.sent).hasSize(1);
        assertThat(store.only().channel()).isEqualTo(EMAIL);
    }

    @Test
    void retriesWhenEveryChannelFailsThenPublishesFailed() {
        approvedTemplate();
        people.put("anna", new Contact("anna@acme.test", null, null));
        email.failure = new IllegalStateException("SMTP down");
        slack.failure = new IllegalStateException("ratelimited");
        request("ntf_1", "anna", NotificationKind.INITIAL);

        dispatcher.dispatchDue();
        assertThat(store.only().status()).isEqualTo(DispatchStatus.PENDING);
        assertThat(store.only().lastError()).isEqualTo("SLACK: ratelimited; EMAIL: SMTP down");
        assertThat(published).isEmpty();

        dispatcher = new Dispatcher(store, store, store, (t, s) -> Optional.ofNullable(people.get(s)),
                List.of(email, slack), t -> List.of(SLACK, EMAIL), links,
                new RetryPolicy(Duration.ofMinutes(1), Duration.ofMinutes(10), 2),
                (topic, event) -> published.add(event), audit::add, TransactionOperations.withoutTransaction(),
                Clock.fixed(T0.plusSeconds(120), ZoneOffset.UTC), Duration.ofMinutes(1), 10);
        dispatcher.dispatchDue();

        assertThat(store.only().status()).isEqualTo(DispatchStatus.FAILED);
        assertThat(published).singleElement().extracting(EventEnvelope::payload)
                .isInstanceOfSatisfying(NotificationFailed.class, f -> assertThat(f.attempts()).isEqualTo(2));
    }

    @Test
    void waitsForAnApprovedTemplate() {
        people.put("anna", new Contact("anna@acme.test", null, null));
        request("ntf_1", "anna", NotificationKind.INITIAL);

        dispatcher.dispatchDue();

        assertThat(email.sent).isEmpty();
        assertThat(store.only().status()).isEqualTo(DispatchStatus.PENDING);
        assertThat(store.only().lastError()).isEqualTo("No approved template for ERROR");
    }

    @Test
    void failsAtOnceWhenNobodyCanBeReached() {
        approvedTemplate();
        request("ntf_1", "ghost", NotificationKind.INITIAL);

        dispatcher.dispatchDue();

        assertThat(store.only().status()).isEqualTo(DispatchStatus.FAILED);
        assertThat(store.only().attempts()).isEqualTo(1);
        assertThat(published).singleElement().extracting(EventEnvelope::payload).isInstanceOf(
                NotificationFailed.class);
    }

    @Test
    void skipsARemindedNotificationThatWasRead() {
        approvedTemplate();
        people.put("anna", new Contact("anna@acme.test", null, null));
        request("ntf_1", "anna", NotificationKind.REMINDER);
        store.markRead("acme", "ntf_1", T0);

        dispatcher.dispatchDue();

        assertThat(store.only().status()).isEqualTo(DispatchStatus.SKIPPED);
        assertThat(email.sent).isEmpty();
        assertThat(published).isEmpty();
    }

    @Test
    void remindersSayWhatTheyAre() {
        approvedTemplate();
        people.put("anna", new Contact("anna@acme.test", null, null));
        request("ntf_1", "anna", NotificationKind.REMINDER);

        dispatcher.dispatchDue();

        assertThat(slack.sent).singleElement().extracting(Message::subject).isEqualTo("Reminder: Recall rcl_1");
    }

    @Test
    void correctionsCarryTheCorrectedAnswersEvenAfterReading() {
        approvedTemplate();
        people.put("anna", new Contact("anna@acme.test", null, null));
        store.markRead("acme", "ntf_1", T0);
        new RequestIntake(store, clock).on(new NotificationRequested("acme", "ntf_1", "rcl_1", "anna",
                NotificationKind.CORRECTION, RecallType.ERROR, Severity.MEDIUM,
                Map.of("recallId", "rcl_1", "corrections", "ans_1: The rate is 5%."), T0));

        dispatcher.dispatchDue();

        assertThat(slack.sent).singleElement().satisfies(m -> {
            assertThat(m.subject()).isEqualTo("Correction: Recall rcl_1");
            assertThat(m.body()).contains("Corrected answers:\nans_1: The rate is 5%.");
        });
    }

    @Test
    void aRedeliveredRequestIsDispatchedOnce() {
        request("ntf_1", "anna", NotificationKind.INITIAL);
        request("ntf_1", "anna", NotificationKind.INITIAL);
        request("ntf_1", "anna", NotificationKind.REMINDER);

        assertThat(store.dispatches).hasSize(2);
    }
}
