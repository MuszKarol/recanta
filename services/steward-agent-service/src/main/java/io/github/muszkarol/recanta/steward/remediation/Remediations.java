package io.github.muszkarol.recanta.steward.remediation;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.crypto.ContentCipher;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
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
import io.github.muszkarol.recanta.contracts.model.ReviewerRole;
import io.github.muszkarol.recanta.steward.remediation.RemediationException.Code;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Answer;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Chunk;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Comparison;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Inputs;
import io.github.muszkarol.recanta.steward.remediation.RemediationPorts.Stored;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Answer remediation: after an approved recall of outdated or wrong knowledge, every answer that cited it is asked
 * again against the replacement version, as its original caller would ask it now. Answers that come out different
 * wait for a steward's review; approved corrections go to recall-service, which tells the people concerned.
 */
public class Remediations {

    public static final String READ_SCOPE = "recall:read";
    public static final String APPROVE_SCOPE = "recall:approve";
    public static final String CORRECTIONS_SCOPE = "remediation:corrections";

    private static final Logger log = LoggerFactory.getLogger(Remediations.class);
    private static final String ACTOR = "steward-agent";
    private static final Set<RecallType> REMEDIABLE = Set.of(RecallType.OUTDATED, RecallType.ERROR);

    /** @param lease how long a worker owns a run before another may take it over; renewed after each answer */
    public record Settings(RetryPolicy retry, Duration lease) {}

    public record ItemView(String answerId, ItemOutcome outcome, @Nullable String note, @Nullable String question,
            @Nullable String original, @Nullable String corrected, boolean excluded) {}

    public record RunView(RemediationRun run, List<ItemView> items) {}

    public record Correction(String answerId, String text) {}

    public record Corrections(String runId, String recallId, List<Correction> corrections) {}

    private final RemediationStore store;
    private final RemediationPorts.RecallInputs recall;
    private final RemediationPorts.Simulator simulator;
    private final RemediationPorts.AnswerWriter writer;
    private final ContentCipher cipher;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final TransactionOperations tx;
    private final Settings settings;
    private final Clock clock;

    public Remediations(RemediationStore store, RemediationPorts.RecallInputs recall,
            RemediationPorts.Simulator simulator, RemediationPorts.AnswerWriter writer, ContentCipher cipher,
            DomainEventPublisher events, AuditClient audit, TransactionOperations tx, Settings settings, Clock clock) {
        this.store = store;
        this.recall = recall;
        this.simulator = simulator;
        this.writer = writer;
        this.cipher = cipher;
        this.events = events;
        this.audit = audit;
        this.tx = tx;
        this.settings = settings;
        this.clock = clock;
    }

    /** A run starts once per recall, when a recall of outdated or wrong knowledge is approved. */
    public boolean start(String tenantId, String recallId, RecallType type, Instant at) {
        if (!REMEDIABLE.contains(type)) {
            return false;
        }
        return store.insert(RemediationRun.queued(Ids.newId("rmd", at), tenantId, recallId, at));
    }

    /** @return false when no run was due */
    public boolean processNext() {
        Optional<RemediationRun> claimed = store.claimDue(clock.instant(), settings.lease());
        claimed.ifPresent(this::process);
        return claimed.isPresent();
    }

    void process(RemediationRun run) {
        Inputs inputs;
        try {
            inputs = recall.inputs(run.tenantId(), run.recallId());
            String reason = "remediation of recall " + run.recallId();
            Set<String> done = store.answered(run.runId());
            for (Answer answer : inputs.answers()) {
                if (done.add(answer.answerId())) {
                    store.insert(assess(run, inputs, answer, reason));
                    store.extendLease(run.runId(), clock.instant().plus(settings.lease()));
                }
            }
        } catch (RemediationPorts.NotRemediable e) {
            store.save(run.ended(RunStatus.SKIPPED, e.getMessage()));
            record(run.tenantId(), "remediation.skipped", run.runId(), "OK", Map.of("reason", e.getMessage()));
            return;
        } catch (RuntimeException e) {
            retry(run, e);
            return;
        }
        List<RemediationItem> items = store.items(run.runId());
        int changed = (int) items.stream().filter(i -> i.outcome() == ItemOutcome.CHANGED).count();
        boolean failed = items.stream().anyMatch(i -> i.outcome() == ItemOutcome.FAILED);
        Instant now = clock.instant();
        RemediationRun next = run.proposed(inputs.replacementVersionId(), inputs.spaceIds(), items.size(), changed,
                failed, inputs.truncated(), now);
        tx.executeWithoutResult(status -> {
            store.save(next);
            events.publish(Topics.REMEDIATION_PROPOSED, EventEnvelope.of("remediation.proposed", run.tenantId(),
                    null, new RemediationProposed(run.tenantId(), run.runId(), run.recallId(),
                            inputs.replacementVersionId(), items.size(), changed, now), now));
            if (next.status() == RunStatus.PROPOSED) {
                requestReview(next, now);
            }
        });
        Map<String, String> outcomes = new HashMap<>();
        for (ItemOutcome outcome : ItemOutcome.values()) {
            long count = items.stream().filter(i -> i.outcome() == outcome).count();
            if (count > 0) {
                outcomes.put(outcome.name(), Long.toString(count));
            }
        }
        outcomes.put("truncated", Boolean.toString(inputs.truncated()));
        record(run.tenantId(), "remediation.proposed", run.runId(), "OK", outcomes);
    }

    private RemediationItem assess(RemediationRun run, Inputs inputs, Answer answer, String reason) {
        Instant now = clock.instant();
        Stored content = answer.content();
        if (content == null || content.question() == null || content.question().isBlank()) {
            return item(run, answer, ItemOutcome.NO_CONTENT, "No stored question and answer", null, null, null, now);
        }
        List<Chunk> chunks;
        try {
            chunks = simulator.search(run.tenantId(), content, List.of(inputs.replacementVersionId()), reason);
        } catch (RemediationPorts.Denied e) {
            return item(run, answer, ItemOutcome.DENIED, e.getMessage(), content.question(), content.answer(), null,
                    now);
        }
        if (chunks.isEmpty()) {
            return item(run, answer, ItemOutcome.NO_REPLACEMENT, "The replacement has nothing for this question",
                    content.question(), content.answer(), null, now);
        }
        Classification classification = Classification.ofLevel(
                chunks.stream().mapToInt(Chunk::classification).max().orElse(0));
        String corrected;
        try {
            corrected = writer.answer(run.tenantId(), classification, content.question(), chunks).strip();
        } catch (RemediationPorts.ModelFailure e) {
            if (run.attempts() + 1 < settings.retry().maxAttempts()) {
                throw e;
            }
            return item(run, answer, ItemOutcome.FAILED, "No new answer: " + e.getMessage(), content.question(),
                    content.answer(), null, now);
        }
        boolean figures = Figures.differ(content.answer(), corrected);
        Comparison comparison;
        try {
            comparison = writer.compare(run.tenantId(), classification, content.question(), content.answer(),
                    corrected);
        } catch (RemediationPorts.ModelFailure e) {
            comparison = new Comparison(true, "Not assessed by the model; review it");
        }
        boolean changed = comparison.changed() || figures;
        String note = figures && !comparison.changed() ? "The figures differ" : comparison.justification();
        return item(run, answer, changed ? ItemOutcome.CHANGED : ItemOutcome.UNCHANGED, note, content.question(),
                content.answer(), corrected, now);
    }

    private RemediationItem item(RemediationRun run, Answer answer, ItemOutcome outcome, @Nullable String note,
            @Nullable String question, @Nullable String original, @Nullable String corrected, Instant now) {
        return new RemediationItem(run.runId(), answer.answerId(), run.tenantId(), outcome,
                note == null ? null : note.substring(0, Math.min(note.length(), 500)), seal(run.tenantId(), question),
                seal(run.tenantId(), original), seal(run.tenantId(), corrected), false, now);
    }

    private void retry(RemediationRun run, RuntimeException e) {
        String error = e.getClass().getSimpleName() + ": " + e.getMessage();
        int attempt = run.attempts() + 1;
        if (attempt >= settings.retry().maxAttempts()) {
            store.save(run.ended(RunStatus.FAILED, error));
            record(run.tenantId(), "remediation.failed", run.runId(), "ERROR", Map.of("error", error));
            log.warn("Remediation {} failed after {} attempts", run.runId(), attempt, e);
        } else {
            store.save(run.retryAt(clock.instant().plus(settings.retry().delayAfter(attempt)), error));
            log.info("Remediation {} will be retried: {}", run.runId(), error);
        }
    }

    private void requestReview(RemediationRun run, Instant now) {
        ReviewerRole steward = new ReviewerRole("STEWARD", run.spaceIds().isEmpty() ? null : "steward",
                APPROVE_SCOPE);
        events.publish(Topics.REVIEW_REQUESTED, EventEnvelope.of("review.requested", run.tenantId(), null,
                new ReviewRequested(run.tenantId(), ReviewKind.REMEDIATION, run.runId(),
                        "Corrected answers for recall " + run.recallId() + ": " + run.changed() + " of "
                                + run.answers(),
                        run.spaceIds(), ACTOR, 1, List.of(steward),
                        Map.of("recallId", run.recallId(), "answers", Integer.toString(run.answers()),
                                "changed", Integer.toString(run.changed())),
                        now, null),
                now));
    }

    /** Applies a reviewer's decision taken in review-service; review-service already checked who may decide. */
    public void onDecision(ReviewDecisionMade d) {
        if (d.kind() != ReviewKind.REMEDIATION) {
            return;
        }
        Instant now = clock.instant();
        Optional<RemediationRun> found = store.find(d.tenantId(), d.subjectId());
        if (found.isEmpty() || !found.get().status().decidable()) {
            log.info("Ignoring decision on remediation {}: not waiting for review", d.subjectId());
            return;
        }
        RemediationRun run = found.get();
        if (!d.reviewerScopes().contains(APPROVE_SCOPE)) {
            stateChanged(run, ReviewStatus.OPEN, List.of(), null, d.reviewerId(), "Reviewer lacks " + APPROVE_SCOPE,
                    now);
            return;
        }
        RemediationRun decided = run.decided(d.approve(), d.reviewerId(), now);
        List<String> corrected = d.approve()
                ? store.items(run.runId()).stream().filter(RemediationItem::corrects).map(RemediationItem::answerId)
                        .toList()
                : List.of();
        tx.executeWithoutResult(status -> {
            store.save(decided);
            stateChanged(decided, d.approve() ? ReviewStatus.APPROVED : ReviewStatus.REJECTED,
                    d.approve() ? List.of(d.reviewerId()) : List.of(), d.approve() ? null : d.reviewerId(), null,
                    null, now);
            if (d.approve()) {
                events.publish(Topics.REMEDIATION_APPROVED, EventEnvelope.of("remediation.approved", run.tenantId(),
                        null, new RemediationApproved(run.tenantId(), run.runId(), run.recallId(), corrected,
                                d.reviewerId(), now), now));
            }
        });
        audit.record(new AuditEvent(now, run.tenantId(), "USER", d.reviewerId(),
                d.approve() ? "remediation.approved" : "remediation.rejected", "remediation", run.runId(), "OK",
                null, Map.of("recallId", run.recallId(), "corrections", Integer.toString(corrected.size()))));
    }

    private void stateChanged(RemediationRun run, ReviewStatus status, List<String> approvedBy,
            @Nullable String rejectedBy, @Nullable String refusedReviewerId, @Nullable String refusedReason,
            Instant now) {
        events.publish(Topics.REVIEW_STATE_CHANGED, EventEnvelope.of("review.state_changed", run.tenantId(), null,
                new ReviewStateChanged(run.tenantId(), ReviewKind.REMEDIATION, run.runId(), status, approvedBy,
                        rejectedBy, refusedReviewerId, refusedReason, now),
                now));
    }

    public List<RemediationRun> runs(CallerContext caller, @Nullable String recallId, int limit) {
        require(caller, READ_SCOPE);
        return recallId == null ? store.recent(caller.tenantId(), limit) : store.forRecall(caller.tenantId(), recallId);
    }

    /** Questions and answers are shown to stewards who review the corrections; every reading is audited. */
    public RunView view(CallerContext caller, String runId) {
        require(caller, READ_SCOPE);
        RemediationRun run = find(caller, runId);
        List<ItemView> items = store.items(runId).stream()
                .map(i -> new ItemView(i.answerId(), i.outcome(), i.note(), open(i.tenantId(), i.questionCt()),
                        open(i.tenantId(), i.originalCt()), open(i.tenantId(), i.correctedCt()), i.excluded()))
                .toList();
        record(caller.tenantId(), "remediation.read", runId, "OK", Map.of("actor", caller.subjectId(),
                "answers", Integer.toString(items.size())));
        return new RunView(run, items);
    }

    /** A steward leaves a correction out, for example when the new answer is itself wrong. */
    public void exclude(CallerContext caller, String runId, String answerId, boolean excluded) {
        require(caller, APPROVE_SCOPE);
        RemediationRun run = find(caller, runId);
        if (run.status() != RunStatus.PROPOSED) {
            throw new RemediationException(Code.CONFLICT, "Remediation " + runId + " is " + run.status());
        }
        RemediationItem item = store.items(runId).stream().filter(i -> i.answerId().equals(answerId)).findFirst()
                .orElseThrow(() -> new RemediationException(Code.NOT_FOUND, "Answer " + answerId + " not in run"));
        if (item.outcome() != ItemOutcome.CHANGED) {
            throw new RemediationException(Code.CONFLICT, "Only changed answers carry a correction");
        }
        store.exclude(runId, answerId, excluded);
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.actorType(), caller.subjectId(),
                "remediation.item_excluded", "remediation", runId, "OK", null,
                Map.of("answerId", answerId, "excluded", Boolean.toString(excluded))));
    }

    /** For recall-service, which sends each person the corrections of the answers they received. */
    public Corrections corrections(CallerContext caller, String runId) {
        require(caller, CORRECTIONS_SCOPE);
        RemediationRun run = find(caller, runId);
        if (run.status() != RunStatus.APPROVED) {
            throw new RemediationException(Code.CONFLICT, "Remediation " + runId + " is " + run.status());
        }
        List<Correction> corrections = store.items(runId).stream().filter(RemediationItem::corrects)
                .map(i -> new Correction(i.answerId(), cipher.decrypt(i.tenantId(), i.correctedCt())))
                .toList();
        record(caller.tenantId(), "remediation.corrections_read", runId, "OK",
                Map.of("client", caller.clientId() == null ? caller.subjectId() : caller.clientId(),
                        "corrections", Integer.toString(corrections.size())));
        return new Corrections(runId, run.recallId(), corrections);
    }

    private RemediationRun find(CallerContext caller, String runId) {
        return store.find(caller.tenantId(), runId)
                .orElseThrow(() -> new RemediationException(Code.NOT_FOUND, "Remediation " + runId + " not found"));
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.scopes().contains(scope)) {
            throw new RemediationException(Code.FORBIDDEN, "Missing scope " + scope);
        }
    }

    private @Nullable String seal(String tenantId, @Nullable String text) {
        return text == null ? null : cipher.encrypt(tenantId, text);
    }

    private @Nullable String open(String tenantId, @Nullable String ciphertext) {
        return ciphertext == null ? null : cipher.decrypt(tenantId, ciphertext);
    }

    private void record(String tenantId, String action, String runId, String decision, Map<String, String> attributes) {
        audit.record(new AuditEvent(clock.instant(), tenantId, "SYSTEM", ACTOR, action, "remediation", runId,
                decision, null, attributes));
    }
}
