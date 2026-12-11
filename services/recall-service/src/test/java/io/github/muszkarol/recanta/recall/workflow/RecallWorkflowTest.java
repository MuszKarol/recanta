package io.github.muszkarol.recanta.recall.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.NotificationRead;
import io.github.muszkarol.recanta.contracts.events.NotificationRequested;
import io.github.muszkarol.recanta.contracts.events.NotificationSent;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.contracts.model.ReviewerRole;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.application.DirectNotificationDelivery;
import io.github.muszkarol.recanta.recall.application.NotificationOutcomes;
import io.github.muszkarol.recanta.recall.application.NotificationReads;
import io.github.muszkarol.recanta.recall.application.NotificationTemplates;
import io.github.muszkarol.recanta.recall.application.QueuedNotificationDelivery;
import io.github.muszkarol.recanta.recall.application.ReadLinks;
import io.github.muszkarol.recanta.recall.application.RecallReviews;
import io.github.muszkarol.recanta.recall.application.RecallService;
import io.github.muszkarol.recanta.recall.application.RecallSettings;
import io.github.muszkarol.recanta.recall.application.RecallSteps;
import io.github.muszkarol.recanta.recall.application.RevocationFeed;
import io.github.muszkarol.recanta.recall.application.port.in.OpenRecall;
import io.github.muszkarol.recanta.recall.application.port.out.NotificationDelivery;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationChannel;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import io.github.muszkarol.recanta.recall.domain.RevocationStatus;
import io.github.muszkarol.recanta.recall.support.InMemoryRecall;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

/** The whole recall lifecycle on Temporal's in-memory test server, with time skipping. */
class RecallWorkflowTest {

    private static final String QUEUE = "recall";
    private static final String DPO_EMAIL = "dpo@acme.test";

    private TestWorkflowEnvironment env;
    private final InMemoryRecall fake = new InMemoryRecall();
    private final InMemoryRelations relations = new InMemoryRelations();
    private RecallService service;
    private RevocationFeed feed;
    private NotificationReads reads;
    private ReadLinks links;

    private final CallerContext olga = person("olga", "recall:write");
    private final CallerContext stefan = person("stefan", "recall:write", "recall:approve");
    private final CallerContext oskar = person("oskar", "recall:approve");
    private final CallerContext dora = person("dora", "recall:approve", "recall:dpo");
    private final CallerContext bot = new CallerContext("acme", "support-bot", null, "support-bot", null, null, null,
            Set.of("knowledge:search", "knowledge:report"));

    @BeforeEach
    void setUp() {
        env = TestWorkflowEnvironment.newInstance();
        links = new ReadLinks("k".repeat(32), "https://recanta.test");
        relations.write(List.of(RelationTuple.of(RelationTuple.user("stefan"), "steward", RelationTuple.space("spc_1")),
                RelationTuple.of(RelationTuple.user("oskar"), "owner", RelationTuple.space("spc_1"))));
        fake.target("spc_1", "doc_1", "ver_1", "chk_1", "chk_2");
        fake.exposure("AGENT", "support-bot", ExposureLevel.DELIVERED, "ans_1");
    }

    /** Starts the worker with the given delivery; tests that do not call it get email from this service. */
    private void start(Function<Clock, NotificationDelivery> deliveryAt) {
        var settings = new RecallSettings(null, null, DPO_EMAIL, "https://recanta.test");
        Clock clock = new WorkflowEnvironmentClock(env);
        NotificationDelivery delivery = deliveryAt.apply(clock);
        var reviews = new RecallReviews(fake);
        var steps = new RecallSteps(fake, fake, fake, fake, fake, fake, delivery, settings, reviews);
        Worker worker = env.newWorker(QUEUE);
        worker.registerWorkflowImplementationTypes(RecallWorkflowImpl.class);
        worker.registerActivitiesImplementations(
                new RecallActivitiesImpl(steps, TransactionOperations.withoutTransaction()));
        env.start();

        var workflows = new TemporalRecallWorkflows(env.getWorkflowClient(), QUEUE, settings.reminderAfter());
        service = new RecallService(fake, fake, workflows, relations, fake, fake, delivery, reviews, clock);
        feed = new RevocationFeed(fake, workflows, fake, fake, clock, 100);
        reads = new NotificationReads(fake, links, fake, clock);
    }

    private NotificationDelivery direct() {
        var templates = new NotificationTemplates(
                type -> "Subject: " + type + " recall {{recallId}}\n{{reason}}\nConfirm: {{readLink}}\n");
        return new DirectNotificationDelivery(templates, links, fake);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    @Test
    void notificationServiceDeliversAndReportsBack() {
        start(clock -> new QueuedNotificationDelivery(fake,
                (tenant, type, values) -> new NotificationTemplates.Message(type + " " + values.get("recallId"),
                        values.get("reason")), clock));
        fake.exposure("USER", "anna", ExposureLevel.DELIVERED, "ans_1");
        fake.emails.put("anna", "anna@acme.test");
        var outcomes = new NotificationOutcomes(fake, fake);

        Recall recall = open(RecallType.ERROR, Severity.LOW);
        awaitStatus(recall, RecallStatus.ASSESSED);
        service.approve(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.NOTIFYING);
        assertThat(service.sample(stefan, recall.recallId()).subject()).isEqualTo("ERROR " + recall.recallId());

        service.approveNotifications(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.MONITORING);
        Notification queued = single(fake.notifications(recall.recallId()));
        assertThat(queued.status()).isEqualTo(NotificationStatus.QUEUED);
        assertThat(fake.mails).isEmpty();
        NotificationRequested requested = (NotificationRequested) fake.events.stream()
                .filter(e -> e.topic().equals(Topics.NOTIFICATION_REQUESTED)).findFirst().orElseThrow().event()
                .payload();
        assertThat(requested.kind()).isEqualTo(NotificationKind.INITIAL);
        assertThat(requested.values()).containsEntry("reason", "Wrong refund period").doesNotContainKey("readLink");

        Instant at = Instant.parse("2026-12-01T12:00:00Z");
        outcomes.on(new NotificationSent("acme", queued.notificationId(), recall.recallId(), "anna",
                NotificationKind.INITIAL, io.github.muszkarol.recanta.contracts.model.NotificationChannel.SLACK, at));
        assertThat(fake.notifications.get(queued.notificationId())).satisfies(n -> {
            assertThat(n.status()).isEqualTo(NotificationStatus.SENT);
            assertThat(n.channel()).isEqualTo(NotificationChannel.SLACK);
            assertThat(n.sentAt()).isEqualTo(at);
        });
        outcomes.on(new NotificationRead("acme", queued.notificationId(), recall.recallId(), "anna", at));
        outcomes.on(new NotificationRead("globex", queued.notificationId(), recall.recallId(), "anna", at));
        feed.ack(bot, single(fake.revocations(recall.recallId())).revocationId(), 1);

        assertThat(result(recall).status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(fake.notifications.get(queued.notificationId()).status()).isEqualTo(NotificationStatus.READ);
        assertThat(fake.events).filteredOn(e -> e.topic().equals(Topics.NOTIFICATION_REQUESTED)).hasSize(1);
    }

    @Test
    void unreadNotificationsGetOneReminderThroughTheService() {
        start(clock -> new QueuedNotificationDelivery(fake,
                (tenant, type, values) -> new NotificationTemplates.Message("s", "b"), clock));
        fake.exposure("USER", "anna", ExposureLevel.DELIVERED, "ans_1");
        fake.emails.put("anna", "anna@acme.test");
        var outcomes = new NotificationOutcomes(fake, fake);

        Recall recall = open(RecallType.ERROR, Severity.LOW);
        awaitStatus(recall, RecallStatus.ASSESSED);
        service.approve(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.NOTIFYING);
        service.approveNotifications(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.MONITORING);
        Notification queued = single(fake.notifications(recall.recallId()));
        outcomes.on(new NotificationSent("acme", queued.notificationId(), recall.recallId(), "anna",
                NotificationKind.INITIAL, io.github.muszkarol.recanta.contracts.model.NotificationChannel.EMAIL,
                Instant.parse("2026-12-01T12:00:00Z")));
        feed.ack(bot, single(fake.revocations(recall.recallId())).revocationId(), 1);

        assertThat(result(recall).status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(fake.events).filteredOn(e -> e.topic().equals(Topics.NOTIFICATION_REQUESTED))
                .extracting(e -> ((NotificationRequested) e.event().payload()).kind())
                .containsExactly(NotificationKind.INITIAL, NotificationKind.REMINDER);
        assertThat(fake.notifications.get(queued.notificationId()).remindedAt()).isNotNull();
    }

    @Test
    void errorRecallContainsRevokesNotifiesRemindsAndCloses() {
        fake.exposure("USER", "anna", ExposureLevel.DELIVERED, "ans_1");
        fake.exposure("USER", "bob", ExposureLevel.CITED, "ans_2");
        fake.exposure("EXTERNAL", "client@partner.test", ExposureLevel.DELIVERED, "ans_3");
        fake.emails.put("anna", "anna@acme.test");

        Recall recall = open(RecallType.ERROR, Severity.MEDIUM);
        awaitStatus(recall, RecallStatus.ASSESSED);
        assertThat(fake.recalls.get(recall.recallId()).spaceIds()).containsExactly("spc_1");
        assertThat(fake.topics()).doesNotContain(Topics.KNOWLEDGE_RECALLED);

        service.approve(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.NOTIFYING);

        KnowledgeRecalled recalled = (KnowledgeRecalled) fake.events.stream()
                .filter(e -> e.topic().equals(Topics.KNOWLEDGE_RECALLED)).findFirst().orElseThrow().event().payload();
        assertThat(recalled.chunkIds()).containsExactly("chk_1", "chk_2");
        Revocation revocation = single(fake.revocations(recall.recallId()));
        assertThat(revocation.agentId()).isEqualTo("support-bot");
        assertThat(revocation.ackDeadline()).isEqualTo(revocation.issuedAt().plus(Duration.ofHours(24)));
        assertThat(fake.notifications(recall.recallId())).extracting(Notification::recipientId)
                .containsExactlyInAnyOrder("anna", "client@partner.test");
        assertThat(fake.mails).isEmpty();
        assertThat(service.sample(stefan, recall.recallId()).subject()).startsWith("ERROR recall " + recall.recallId());

        service.approveNotifications(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.MONITORING);
        assertThat(fake.mailsTo("anna@acme.test")).hasSize(1);
        assertThat(fake.notifications(recall.recallId())).filteredOn(n -> n.channel() == NotificationChannel.EXPORT)
                .extracting(Notification::status).containsExactly(NotificationStatus.EXPORTED);

        RevocationFeed.Page page = feed.since(bot, null);
        assertThat(page.items()).extracting(Revocation::revocationId).containsExactly(revocation.revocationId());
        feed.ack(bot, revocation.revocationId(), 2);

        RecallOutcome outcome = result(recall);
        assertThat(outcome.status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(outcome.revocationsIssued()).isEqualTo(1);
        assertThat(outcome.notificationsSent()).isEqualTo(1);
        assertThat(fake.mailsTo("anna@acme.test")).extracting(InMemoryRecall.Mail::subject)
                .last().asString().startsWith("Reminder: ");
        assertThat(fake.recalls.get(recall.recallId()).status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(fake.topics()).contains(Topics.RECALL_OPENED, Topics.RECALL_APPROVED, Topics.REVOCATION_ISSUED,
                Topics.REVOCATION_ACKED, Topics.RECALL_CLOSED);
    }

    @Test
    void containsAndRevokesVersionsDerivedFromCitingAnswers() {
        fake.derivedTarget("spc_2", "doc_9", "ver_9", "ans_1", "chk_9");
        fake.exposure("USER", "anna", ExposureLevel.DELIVERED, "ans_1");

        Recall recall = open(RecallType.ERROR, Severity.MEDIUM);
        awaitStatus(recall, RecallStatus.ASSESSED);
        assertThat(fake.recalls.get(recall.recallId()).spaceIds()).containsExactly("spc_1");

        service.approve(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.NOTIFYING);

        KnowledgeRecalled recalled = (KnowledgeRecalled) fake.events.stream()
                .filter(e -> e.topic().equals(Topics.KNOWLEDGE_RECALLED)).findFirst().orElseThrow().event().payload();
        assertThat(recalled.versionIds()).containsExactly("ver_1", "ver_9");
        assertThat(recalled.chunkIds()).containsExactly("chk_1", "chk_2", "chk_9");
        assertThat(recalled.spaceIds()).containsExactly("spc_1");
        assertThat(fake.revocations(recall.recallId())).extracting(Revocation::documentId)
                .containsExactlyInAnyOrder("doc_1", "doc_9");
        assertThat(fake.audit).filteredOn(a -> a.action().equals("recall.contained")).singleElement()
                .satisfies(a -> assertThat(a.attributes()).containsEntry("derivedVersions", "ver_9"));
    }

    @Test
    void readConfirmationStopsTheReminder() {
        fake.exposure("USER", "anna", ExposureLevel.DELIVERED, "ans_1");
        fake.emails.put("anna", "anna@acme.test");
        Recall recall = open(RecallType.ERROR, Severity.LOW);
        awaitStatus(recall, RecallStatus.ASSESSED);
        service.approve(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.NOTIFYING);
        service.approveNotifications(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.MONITORING);

        Notification sent = single(fake.notifications(recall.recallId()));
        assertThat(reads.confirm(sent.notificationId(), "forged")).isFalse();
        String token = links.link(sent.notificationId()).replaceFirst(".*token=", "");
        assertThat(reads.confirm(sent.notificationId(), token)).isTrue();
        feed.ack(bot, single(fake.revocations(recall.recallId())).revocationId(), 1);

        assertThat(result(recall).status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(fake.mailsTo("anna@acme.test")).hasSize(1);
        assertThat(fake.notifications.get(sent.notificationId()).status()).isEqualTo(NotificationStatus.READ);
    }

    @Test
    void highSeverityNeedsTwoPeopleAndEscalatesOverdueRevocations() {
        Recall recall = open(RecallType.POISONED, Severity.HIGH);
        awaitStatus(recall, RecallStatus.ASSESSED);

        assertThatThrownBy(() -> service.approve(olga, recall.recallId()))
                .isInstanceOfSatisfying(RecallException.class,
                        e -> assertThat(e.code()).isEqualTo(RecallException.Code.FORBIDDEN));
        service.approve(stefan, recall.recallId());
        assertThatThrownBy(() -> service.approve(stefan, recall.recallId()))
                .isInstanceOfSatisfying(RecallException.class,
                        e -> assertThat(e.code()).isEqualTo(RecallException.Code.CONFLICT));
        env.sleep(Duration.ofMinutes(5));
        assertThat(fake.recalls.get(recall.recallId()).status()).isEqualTo(RecallStatus.ASSESSED);

        service.approve(oskar, recall.recallId());
        awaitStatus(recall, RecallStatus.MONITORING);
        Revocation revocation = single(fake.revocations(recall.recallId()));

        env.sleep(Duration.ofHours(9));
        await(() -> fake.revocations.get(revocation.revocationId()).status() == RevocationStatus.OVERDUE);
        assertThat(fake.topics()).contains(Topics.REVOCATION_OVERDUE);

        feed.ack(bot, revocation.revocationId(), 4);
        assertThat(result(recall).status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(fake.auditActions()).contains("revocation.overdue");
    }

    @Test
    void cancelledRecallChangesNothing() {
        Recall recall = open(RecallType.ERROR, Severity.MEDIUM);
        awaitStatus(recall, RecallStatus.ASSESSED);

        service.cancel(olga, recall.recallId(), "False alarm");

        RecallOutcome outcome = result(recall);
        assertThat(outcome.status()).isEqualTo(RecallStatus.CANCELLED);
        Recall cancelled = fake.recalls.get(recall.recallId());
        assertThat(cancelled.status()).isEqualTo(RecallStatus.CANCELLED);
        assertThat(cancelled.closeReason()).isEqualTo("False alarm");
        assertThat(fake.revocations).isEmpty();
        assertThat(fake.topics()).doesNotContain(Topics.KNOWLEDGE_RECALLED, Topics.REVOCATION_ISSUED);
    }

    private <T> List<T> published(Class<T> type) {
        return fake.events.stream().map(p -> p.event().payload()).filter(type::isInstance).map(type::cast).toList();
    }

    private ReviewDecisionMade decision(Recall recall, String reviewer, boolean approve, String... scopes) {
        return new ReviewDecisionMade("acme", "rev_1", ReviewKind.RECALL, recall.recallId(), reviewer, approve,
                approve ? null : "Not an error", null, List.of(scopes), Instant.now());
    }

    @Test
    void reviewQueueGetsTheRolesTheSeverityNeedsAndItsDecisionsApply() {
        Recall recall = open(RecallType.POISONED, Severity.HIGH);
        awaitStatus(recall, RecallStatus.ASSESSED);

        ReviewRequested requested = single(published(ReviewRequested.class));
        assertThat(requested.subjectId()).isEqualTo(recall.recallId());
        assertThat(requested.spaceIds()).containsExactly("spc_1");
        assertThat(requested.submittedBy()).isEqualTo("olga");
        assertThat(requested.requiredApprovals()).isEqualTo(2);
        assertThat(requested.eligibleReviewers()).containsExactly(
                new ReviewerRole("STEWARD", "steward", "recall:approve"),
                new ReviewerRole("SPACE_OWNER", "owner", "recall:approve"));
        assertThat(requested.dueAt()).isEqualTo(fake.recalls.get(recall.recallId()).breachDeadline());

        service.onDecision(decision(recall, "stefan", true, "recall:approve"));
        assertThat(published(ReviewStateChanged.class).getLast().approvedBy()).containsExactly("stefan");
        service.onDecision(decision(recall, "oskar", true, "recall:approve"));

        awaitStatus(recall, RecallStatus.MONITORING);
        assertThat(published(ReviewStateChanged.class)).extracting(ReviewStateChanged::status)
                .containsExactly(ReviewStatus.OPEN, ReviewStatus.OPEN, ReviewStatus.APPROVED);
    }

    @Test
    void refusedReviewDecisionIsReportedAndARejectionCancels() {
        Recall recall = open(RecallType.ERROR, Severity.MEDIUM);
        awaitStatus(recall, RecallStatus.ASSESSED);

        // the review forwarded no approve scope, so recall-service refuses
        service.onDecision(decision(recall, "stefan", true));
        ReviewStateChanged refused = published(ReviewStateChanged.class).getLast();
        assertThat(refused.status()).isEqualTo(ReviewStatus.OPEN);
        assertThat(refused.refusedReviewerId()).isEqualTo("stefan");
        assertThat(refused.refusedReason()).isEqualTo("Token lacks scope recall:approve");

        service.onDecision(decision(recall, "stefan", false, "recall:approve"));

        assertThat(result(recall).status()).isEqualTo(RecallStatus.CANCELLED);
        assertThat(fake.recalls.get(recall.recallId()).closeReason()).isEqualTo("rejected: Not an error");
        assertThat(published(ReviewStateChanged.class)).extracting(ReviewStateChanged::status)
                .containsExactly(ReviewStatus.OPEN, ReviewStatus.REJECTED, ReviewStatus.WITHDRAWN);
        assertThat(fake.auditActions()).contains("recall.rejected");
    }

    @Test
    void outdatedRecallDoesNotBlockAndNotifiesCitations() {
        fake.exposure("USER", "bob", ExposureLevel.CITED, "ans_2");
        fake.exposure("USER", "carl", ExposureLevel.RETRIEVED);
        Recall recall = open(RecallType.OUTDATED, Severity.LOW);
        awaitStatus(recall, RecallStatus.ASSESSED);
        service.approve(stefan, recall.recallId());
        awaitStatus(recall, RecallStatus.NOTIFYING);

        assertThat(fake.topics()).doesNotContain(Topics.KNOWLEDGE_RECALLED).contains(Topics.REVOCATION_ISSUED);
        assertThat(fake.notifications(recall.recallId())).extracting(Notification::recipientId).containsExactly("bob");

        service.close(stefan, recall.recallId(), "Replacement published, agents informed");
        assertThat(result(recall).status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(fake.notifications(recall.recallId())).extracting(Notification::status)
                .containsExactly(NotificationStatus.DRAFT);
    }

    @Test
    void leakWithPersonalDataKeepsTheGdprClockRunning() {
        fake.dataSubjects = 3;
        Recall recall = open(RecallType.LEAK, Severity.CRITICAL);
        awaitStatus(recall, RecallStatus.ASSESSED);
        service.approve(stefan, recall.recallId());
        service.approve(dora, recall.recallId());
        awaitStatus(recall, RecallStatus.MONITORING);

        KnowledgeRecalled recalled = (KnowledgeRecalled) fake.events.stream()
                .filter(e -> e.topic().equals(Topics.KNOWLEDGE_RECALLED)).findFirst().orElseThrow().event().payload();
        assertThat(recalled.freezeSpaces()).isTrue();
        feed.ack(bot, single(fake.revocations(recall.recallId())).revocationId(), 1);

        assertThat(result(recall).status()).isEqualTo(RecallStatus.CLOSED);
        assertThat(fake.mailsTo(DPO_EMAIL)).extracting(InMemoryRecall.Mail::subject).containsExactly(
                "GDPR breach clock: 48 h left for recall " + recall.recallId(),
                "GDPR breach clock: 24 h left for recall " + recall.recallId(),
                "GDPR breach clock: 6 h left for recall " + recall.recallId(),
                "GDPR breach clock: 0 h left for recall " + recall.recallId());
    }

    private Recall open(RecallType type, Severity severity) {
        if (service == null) {
            start(clock -> direct());
        }
        return service.open(olga, new OpenRecall(type, severity, "Wrong refund period",
                new RecallScope(List.of("ver_1"), List.of(), List.of(), List.of(), null, null), null, null));
    }

    private RecallOutcome result(Recall recall) {
        return env.getWorkflowClient().newUntypedWorkflowStub(recall.recallId()).getResult(RecallOutcome.class);
    }

    private void awaitStatus(Recall recall, RecallStatus status) {
        await(() -> fake.recalls.get(recall.recallId()).status() == status);
    }

    private static void await(BooleanSupplier condition) {
        long until = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > until) {
                throw new AssertionError("Condition not reached in time");
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }

    private static <T> T single(List<T> items) {
        assertThat(items).hasSize(1);
        return items.getFirst();
    }

    private static CallerContext person(String id, String... scopes) {
        return new CallerContext("acme", id, null, "console", null, null, null, Set.of(scopes));
    }

    /** Services read the same skipped time as the workflow. */
    private static final class WorkflowEnvironmentClock extends Clock {

        private final TestWorkflowEnvironment env;

        WorkflowEnvironmentClock(TestWorkflowEnvironment env) {
            this.env = env;
        }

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
            return Instant.ofEpochMilli(env.currentTimeMillis());
        }
    }
}
