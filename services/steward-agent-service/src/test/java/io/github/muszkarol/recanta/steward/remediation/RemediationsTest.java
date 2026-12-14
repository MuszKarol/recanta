package io.github.muszkarol.recanta.steward.remediation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.crypto.LocalContentCipher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.contracts.events.RemediationApproved;
import io.github.muszkarol.recanta.contracts.events.RemediationProposed;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Answer;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Chunk;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Comparison;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Inputs;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Stored;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class RemediationsTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    final MemoryStore store = new MemoryStore();
    final List<EventEnvelope<?>> events = new ArrayList<>();
    final Map<String, String> topics = new ConcurrentHashMap<>();
    final List<AuditEvent> audit = new ArrayList<>();
    final LocalContentCipher cipher = new LocalContentCipher(new byte[32], "remediation");
    final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    final List<String> searches = new ArrayList<>();

    Inputs inputs = new Inputs("rcl_1", List.of("spc_1"), "ver_2", List.of(
            new Answer("ans_1", stored("How long is the refund period?", "The refund period is 14 days.")),
            new Answer("ans_2", stored("Who approves refunds?", "The team lead approves refunds.")),
            new Answer("ans_3", null),
            new Answer("ans_4", stored("What about gift cards?", "Gift cards are not refundable.")),
            new Answer("ans_5", stored("Can Bob see payroll?", "Yes."))), false);

    RuntimeException inputsFailure;
    boolean modelDown;
    boolean writerDown;

    final RemediationPorts.Simulator simulator = (tenant, original, versions, reason) -> {
        searches.add(original.question() + "|" + versions + "|" + reason);
        return switch (original.question()) {
            case "What about gift cards?" -> List.of();
            case "Can Bob see payroll?" -> throw new RemediationPorts.Denied("no access");
            default -> List.of(new Chunk("chk_9", "Refunds within 30 days. The team lead approves refunds.", 1));
        };
    };

    final RemediationPorts.AnswerWriter writer = new RemediationPorts.AnswerWriter() {
        @Override
        public String answer(String tenantId, Classification classification, String question, List<Chunk> chunks) {
            if (writerDown) {
                throw new RemediationPorts.ModelFailure("gateway down", null);
            }
            return question.startsWith("How long") ? "The refund period is 30 days."
                    : "The team lead approves refunds.";
        }

        @Override
        public Comparison compare(String tenantId, Classification classification, String question, String original,
                String corrected) {
            if (modelDown) {
                throw new RemediationPorts.ModelFailure("down", null);
            }
            return new Comparison(false, "Same meaning");
        }
    };

    Remediations remediations = new Remediations(store, (tenant, recallId) -> {
        if (inputsFailure != null) {
            throw inputsFailure;
        }
        return inputs;
    }, simulator, writer, cipher, (topic, event) -> {
        events.add(event);
        topics.put(event.eventId(), topic);
    }, audit::add, TransactionOperations.withoutTransaction(),
            new Remediations.Settings(new RetryPolicy(Duration.ofMinutes(1), Duration.ofHours(1), 3),
                    Duration.ofMinutes(10)),
            clock);

    @Test
    void aModelOutageIsRetriedAndOnlyTheLastAttemptRecordsFailedAnswersForReview() {
        writerDown = true;
        remediations.start("acme", "rcl_1", RecallType.OUTDATED, T0);
        remediations.process(store.only());

        assertThat(store.only().status()).isEqualTo(RunStatus.QUEUED);
        assertThat(store.only().attempts()).isEqualTo(1);
        assertThat(store.items(store.only().runId())).extracting(RemediationItem::outcome)
                .doesNotContain(ItemOutcome.FAILED);

        remediations.process(store.only());
        remediations.process(store.only());

        RemediationRun run = store.only();
        assertThat(run.status()).isEqualTo(RunStatus.PROPOSED);
        assertThat(run.changed()).isZero();
        assertThat(store.items(run.runId())).filteredOn(i -> i.outcome() == ItemOutcome.FAILED)
                .extracting(RemediationItem::answerId).containsExactlyInAnyOrder("ans_1", "ans_2");
        assertThat(events).extracting(EventEnvelope::payload).hasAtLeastOneElementOfType(ReviewRequested.class);
    }

    static Stored stored(String question, String answer) {
        return new Stored(question, answer, "anna", "support-bot", "anna", "support");
    }

    @Test
    void startsOnceForOutdatedOrWrongKnowledgeOnly() {
        assertThat(remediations.start("acme", "rcl_1", RecallType.OUTDATED, T0)).isTrue();
        assertThat(remediations.start("acme", "rcl_1", RecallType.OUTDATED, T0)).isFalse();
        assertThat(remediations.start("acme", "rcl_2", RecallType.LEAK, T0)).isFalse();
        assertThat(store.runs).hasSize(1);
    }

    @Test
    void asksEveryCitedAnswerAgainAndProposesTheChangedOnes() {
        remediations.start("acme", "rcl_1", RecallType.OUTDATED, T0);

        assertThat(remediations.processNext()).isTrue();
        assertThat(remediations.processNext()).isFalse();

        RemediationRun run = store.only();
        assertThat(run.status()).isEqualTo(RunStatus.PROPOSED);
        assertThat(run.answers()).isEqualTo(5);
        assertThat(run.changed()).isEqualTo(1);
        assertThat(store.items(run.runId())).extracting(RemediationItem::answerId, RemediationItem::outcome)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("ans_1", ItemOutcome.CHANGED),
                        org.assertj.core.groups.Tuple.tuple("ans_2", ItemOutcome.UNCHANGED),
                        org.assertj.core.groups.Tuple.tuple("ans_3", ItemOutcome.NO_CONTENT),
                        org.assertj.core.groups.Tuple.tuple("ans_4", ItemOutcome.NO_REPLACEMENT),
                        org.assertj.core.groups.Tuple.tuple("ans_5", ItemOutcome.DENIED));
        RemediationItem changed = item(run, "ans_1");
        assertThat(changed.note()).isEqualTo("The figures differ");
        assertThat(changed.correctedCt()).doesNotContain("30 days");
        assertThat(cipher.decrypt("acme", changed.correctedCt())).isEqualTo("The refund period is 30 days.");
        assertThat(searches).contains("How long is the refund period?|[ver_2]|remediation of recall rcl_1");
        assertThat(payload(ReviewRequested.class)).satisfies(r -> {
            assertThat(r.kind()).isEqualTo(ReviewKind.REMEDIATION);
            assertThat(r.subjectId()).isEqualTo(run.runId());
            assertThat(r.spaceIds()).containsExactly("spc_1");
            assertThat(r.eligibleReviewers()).singleElement().satisfies(role -> {
                assertThat(role.relation()).isEqualTo("steward");
                assertThat(role.scope()).isEqualTo(Remediations.APPROVE_SCOPE);
            });
        });
        assertThat(payload(RemediationProposed.class).changed()).isEqualTo(1);
    }

    @Test
    void anAnswerTheModelCannotCompareWaitsForReview() {
        modelDown = true;
        inputs = new Inputs("rcl_1", List.of(), "ver_2", List.of(
                new Answer("ans_2", stored("Who approves refunds?", "The team lead approves refunds."))), false);
        remediations.start("acme", "rcl_1", RecallType.ERROR, T0);

        remediations.processNext();

        RemediationItem item = item(store.only(), "ans_2");
        assertThat(item.outcome()).isEqualTo(ItemOutcome.CHANGED);
        assertThat(item.note()).contains("Not assessed");
        assertThat(payload(ReviewRequested.class).eligibleReviewers().getFirst().relation()).isNull();
    }

    @Test
    void nothingChangedNeedsNoReview() {
        inputs = new Inputs("rcl_1", List.of(), "ver_2", List.of(
                new Answer("ans_2", stored("Who approves refunds?", "The team lead approves refunds."))), false);
        remediations.start("acme", "rcl_1", RecallType.OUTDATED, T0);

        remediations.processNext();

        assertThat(store.only().status()).isEqualTo(RunStatus.NOTHING_TO_CORRECT);
        assertThat(events).singleElement().extracting(EventEnvelope::payload).isInstanceOf(RemediationProposed.class);
    }

    @Test
    void aRecallWithoutReplacementIsSkippedAndOutagesAreRetried() {
        remediations.start("acme", "rcl_1", RecallType.OUTDATED, T0);
        inputsFailure = new IllegalStateException("recall-service down");

        remediations.processNext();

        RemediationRun retried = store.only();
        assertThat(retried.status()).isEqualTo(RunStatus.QUEUED);
        assertThat(retried.attempts()).isEqualTo(1);
        assertThat(retried.nextAttemptAt()).isAfter(T0);

        store.runs.put(retried.runId(), retried.retryAt(T0, "x"));
        inputsFailure = new RemediationPorts.NotRemediable("Recall rcl_1 names no replacement version");
        remediations.processNext();

        assertThat(store.only().status()).isEqualTo(RunStatus.SKIPPED);
        assertThat(store.only().lastError()).contains("no replacement");
    }

    @Test
    void approvalPublishesTheCorrectionsNotExcluded() {
        RemediationRun run = proposed();
        CallerContext steward = caller("olga", Remediations.APPROVE_SCOPE, Remediations.READ_SCOPE);
        assertThatThrownBy(() -> remediations.exclude(steward, run.runId(), "ans_2", true))
                .isInstanceOf(RemediationException.class).hasMessageContaining("Only changed");

        remediations.onDecision(decision(run, true, List.of(Remediations.APPROVE_SCOPE)));
        remediations.onDecision(decision(run, true, List.of(Remediations.APPROVE_SCOPE)));

        assertThat(store.only().status()).isEqualTo(RunStatus.APPROVED);
        assertThat(store.only().decidedBy()).isEqualTo("olga");
        assertThat(events.stream().filter(e -> e.payload() instanceof RemediationApproved)).singleElement()
                .satisfies(e -> {
                    assertThat(topics.get(e.eventId())).isEqualTo(Topics.REMEDIATION_APPROVED);
                    assertThat(((RemediationApproved) e.payload()).answerIds()).containsExactly("ans_1");
                });
        assertThat(payload(ReviewStateChanged.class).status()).isEqualTo(ReviewStatus.APPROVED);

        CallerContext recall = caller("recall-service", Remediations.CORRECTIONS_SCOPE);
        Remediations.Corrections corrections = remediations.corrections(recall, run.runId());
        assertThat(corrections.recallId()).isEqualTo("rcl_1");
        assertThat(corrections.corrections()).containsExactly(
                new Remediations.Correction("ans_1", "The refund period is 30 days."));
    }

    @Test
    void excludedCorrectionsAreNotSent() {
        RemediationRun run = proposed();
        remediations.exclude(caller("olga", Remediations.APPROVE_SCOPE), run.runId(), "ans_1", true);

        remediations.onDecision(decision(run, true, List.of(Remediations.APPROVE_SCOPE)));

        assertThat(payload(RemediationApproved.class).answerIds()).isEmpty();
        assertThat(remediations.corrections(caller("recall-service", Remediations.CORRECTIONS_SCOPE), run.runId())
                .corrections()).isEmpty();
    }

    @Test
    void aReviewerWithoutTheScopeIsRefusedAndRejectionSendsNothing() {
        RemediationRun run = proposed();

        remediations.onDecision(decision(run, true, List.of()));
        assertThat(store.only().status()).isEqualTo(RunStatus.PROPOSED);
        assertThat(payload(ReviewStateChanged.class).refusedReviewerId()).isEqualTo("olga");

        remediations.onDecision(decision(run, false, List.of(Remediations.APPROVE_SCOPE)));
        assertThat(store.only().status()).isEqualTo(RunStatus.REJECTED);
        assertThat(events).noneMatch(e -> e.payload() instanceof RemediationApproved);
        assertThatThrownBy(() -> remediations.corrections(caller("recall-service", Remediations.CORRECTIONS_SCOPE),
                run.runId())).isInstanceOf(RemediationException.class).hasMessageContaining("REJECTED");
    }

    @Test
    void stewardsReadTheTextsAndEveryReadingIsAudited() {
        RemediationRun run = proposed();

        assertThatThrownBy(() -> remediations.view(caller("eve"), run.runId()))
                .isInstanceOf(RemediationException.class);
        Remediations.RunView view = remediations.view(caller("olga", Remediations.READ_SCOPE), run.runId());

        assertThat(view.items()).filteredOn(i -> i.answerId().equals("ans_1")).singleElement().satisfies(i -> {
            assertThat(i.question()).isEqualTo("How long is the refund period?");
            assertThat(i.original()).isEqualTo("The refund period is 14 days.");
            assertThat(i.corrected()).isEqualTo("The refund period is 30 days.");
        });
        assertThat(audit).anySatisfy(e -> assertThat(e.action()).isEqualTo("remediation.read"));
        assertThat(remediations.view(caller("olga", Remediations.READ_SCOPE), run.runId()).run().runId())
                .isEqualTo(run.runId());
        CallerContext other = new CallerContext("globex", "olga", null, "console", null, null, null,
                Set.of(Remediations.READ_SCOPE));
        assertThatThrownBy(() -> remediations.view(other, run.runId())).isInstanceOf(RemediationException.class)
                .hasMessageContaining("not found");
    }

    RemediationRun proposed() {
        remediations.start("acme", "rcl_1", RecallType.OUTDATED, T0);
        remediations.processNext();
        events.clear();
        return store.only();
    }

    RemediationItem item(RemediationRun run, String answerId) {
        return store.items(run.runId()).stream().filter(i -> i.answerId().equals(answerId)).findFirst()
                .orElseThrow();
    }

    <T> T payload(Class<T> type) {
        return events.stream().map(EventEnvelope::payload).filter(type::isInstance).map(type::cast)
                .reduce((first, second) -> second).orElseThrow();
    }

    static ReviewDecisionMade decision(RemediationRun run, boolean approve, List<String> scopes) {
        return new ReviewDecisionMade("acme", "rev_1", ReviewKind.REMEDIATION, run.runId(), "olga", approve, null,
                null, scopes, T0);
    }

    static CallerContext caller(String subject, String... scopes) {
        return new CallerContext("acme", subject, null, "console", null, null, null, Set.of(scopes));
    }

    static class MemoryStore implements RemediationStore {

        final Map<String, RemediationRun> runs = new ConcurrentHashMap<>();
        final Map<String, RemediationItem> items = new ConcurrentHashMap<>();
        final Set<String> leased = new HashSet<>();

        RemediationRun only() {
            assertThat(runs).hasSize(1);
            return runs.values().iterator().next();
        }

        @Override
        public boolean insert(RemediationRun run) {
            boolean exists = runs.values().stream().anyMatch(r -> r.tenantId().equals(run.tenantId())
                    && r.recallId().equals(run.recallId()));
            if (!exists) {
                runs.put(run.runId(), run);
            }
            return !exists;
        }

        @Override
        public Optional<RemediationRun> claimDue(Instant now, Duration lease) {
            Optional<RemediationRun> due = runs.values().stream()
                    .filter(r -> r.status() == RunStatus.QUEUED && !r.nextAttemptAt().isAfter(now))
                    .filter(r -> !leased.contains(r.runId()))
                    .min(Comparator.comparing(RemediationRun::nextAttemptAt));
            due.ifPresent(r -> leased.add(r.runId()));
            return due;
        }

        @Override
        public void extendLease(String runId, Instant until) {}

        @Override
        public void save(RemediationRun run) {
            runs.put(run.runId(), run);
            leased.remove(run.runId());
        }

        @Override
        public Optional<RemediationRun> find(String tenantId, String runId) {
            return Optional.ofNullable(runs.get(runId)).filter(r -> r.tenantId().equals(tenantId));
        }

        @Override
        public List<RemediationRun> forRecall(String tenantId, String recallId) {
            return runs.values().stream().filter(r -> r.tenantId().equals(tenantId) && r.recallId().equals(recallId))
                    .toList();
        }

        @Override
        public List<RemediationRun> recent(String tenantId, int limit) {
            return runs.values().stream().filter(r -> r.tenantId().equals(tenantId)).limit(limit).toList();
        }

        @Override
        public void insert(RemediationItem item) {
            items.putIfAbsent(item.runId() + "/" + item.answerId(), item);
        }

        @Override
        public Set<String> answered(String runId) {
            Set<String> ids = new HashSet<>();
            items.values().stream().filter(i -> i.runId().equals(runId)).forEach(i -> ids.add(i.answerId()));
            return ids;
        }

        @Override
        public List<RemediationItem> items(String runId) {
            return items.values().stream().filter(i -> i.runId().equals(runId))
                    .sorted(Comparator.comparing(RemediationItem::answerId)).toList();
        }

        @Override
        public boolean exclude(String runId, String answerId, boolean excluded) {
            RemediationItem i = items.get(runId + "/" + answerId);
            if (i == null) {
                return false;
            }
            items.put(runId + "/" + answerId, new RemediationItem(i.runId(), i.answerId(), i.tenantId(), i.outcome(),
                    i.note(), i.questionCt(), i.originalCt(), i.correctedCt(), excluded, i.createdAt()));
            return true;
        }
    }
}
