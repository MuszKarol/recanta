package io.github.muszkarol.recanta.ledger.answer;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.ledger.LedgerException.Code;
import io.github.muszkarol.recanta.ledger.LedgerException;
import io.github.muszkarol.recanta.ledger.content.AnswerContents;
import io.github.muszkarol.recanta.ledger.content.SealedContent;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptClaims;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptIssuer;
import io.github.muszkarol.recanta.ledger.retrieval.Retrieval;
import io.github.muszkarol.recanta.ledger.retrieval.RetrievalStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Records what an agent answered from retrieved knowledge and who received it. Retrievals must belong to the
 * caller; citations outside them are kept but flagged for review. Returns a signed receipt. usage-trace-service
 * chains the citations from the published {@code answer.reported} event. The question and answer text are kept,
 * encrypted, only for tenants that enabled content storage.
 */
public class AnswerService {

    public static final String REPORT_SCOPE = "knowledge:report";

    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Duration POLL = Duration.ofMillis(200);

    private final AnswerStore answers;
    private final RetrievalStore retrievals;
    private final ReceiptIssuer receipts;
    private final AnswerContents contents;
    private final DomainEventPublisher events;
    private final TransactionOperations tx;
    private final Duration requestWait;
    private final Clock clock;

    public AnswerService(AnswerStore answers, RetrievalStore retrievals, ReceiptIssuer receipts,
            AnswerContents contents, DomainEventPublisher events, TransactionOperations tx, Duration requestWait,
            Clock clock) {
        this.answers = answers;
        this.retrievals = retrievals;
        this.receipts = receipts;
        this.contents = contents;
        this.events = events;
        this.tx = tx;
        this.requestWait = requestWait;
        this.clock = clock;
    }

    public AnswerReceipt report(CallerContext caller, AnswerReport report) {
        if (!caller.hasScope(REPORT_SCOPE)) {
            throw new LedgerException(Code.FORBIDDEN, "Token lacks scope " + REPORT_SCOPE);
        }
        if (report.requestIds().isEmpty() || !SHA256.matcher(report.answerHash()).matches()) {
            throw new LedgerException(Code.INVALID, "requestIds and a lowercase hex SHA-256 answerHash are required");
        }
        if (report.content() != null) {
            contents.check(caller.tenantId(), report.answerHash(), report.content());
        }
        Optional<Answer> existing = answers.findByHash(caller.tenantId(), caller.agentId(), report.answerHash());
        if (existing.isPresent()) {
            Answer a = existing.get();
            return new AnswerReceipt(a.answerId(), a.receipt(), a.citationOutsideRetrieval(),
                    contents.stored(a.tenantId(), a.answerId()));
        }
        List<Retrieval> retrieved = awaitRetrievals(caller.tenantId(), report.requestIds());
        for (Retrieval r : retrieved) {
            if (!r.subjectId().equals(caller.subjectId()) || !r.agentId().equals(caller.agentId())) {
                throw new LedgerException(Code.NOT_OWNER, "Request " + r.requestId() + " belongs to another caller");
            }
        }
        Set<String> retrievedChunks = retrieved.stream().map(Retrieval::chunkId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<String> cited = List.copyOf(new LinkedHashSet<>(report.citedChunkIds()));
        boolean outside = cited.stream().anyMatch(c -> !retrievedChunks.contains(c));

        Instant now = clock.instant();
        String answerId = Ids.newId("ans", now);
        String receipt = receipts.issue(new ReceiptClaims("recanta", answerId, caller.tenantId(), caller.agentId(),
                report.answerHash(), cited, now.getEpochSecond()));
        Answer answer = new Answer(answerId, caller.tenantId(), caller.subjectId(), caller.agentId(),
                report.answerHash(), report.requestIds(), cited, outside, report.recipients(), report.deliveries(),
                receipt, now);

        SealedContent sealed = report.content() == null ? null
                : contents.seal(caller.tenantId(), answerId, report.content(), caller.purpose(),
                        caller.actorId() == null ? null : caller.subjectId(), now);

        tx.executeWithoutResult(status -> {
            answers.insert(answer);
            if (sealed != null) {
                contents.store(sealed);
            }
            publish(caller, answer, "answer.reported");
        });
        return new AnswerReceipt(answerId, receipt, outside, sealed != null);
    }

    public void addDelivery(CallerContext caller, String answerId, Delivery delivery) {
        if (!caller.hasScope(REPORT_SCOPE)) {
            throw new LedgerException(Code.FORBIDDEN, "Token lacks scope " + REPORT_SCOPE);
        }
        Answer answer = answers.find(caller.tenantId(), answerId)
                .filter(a -> a.agentId().equals(caller.agentId()))
                .orElseThrow(() -> new LedgerException(Code.NOT_FOUND, "Answer " + answerId + " not found"));
        tx.executeWithoutResult(status -> {
            answers.addDelivery(answerId, delivery);
            List<Delivery> deliveries = new ArrayList<>(answer.deliveries());
            deliveries.add(delivery);
            publish(caller, new Answer(answer.answerId(), answer.tenantId(), answer.subjectId(), answer.agentId(),
                    answer.answerHash(), answer.requestIds(), answer.citedChunkIds(), answer.citationOutsideRetrieval(),
                    answer.recipients(), deliveries, answer.receipt(), answer.reportedAt()), "answer.delivery_added");
        });
    }

    /** Usage events of low classification are written asynchronously, so a fast report may arrive first. */
    private List<Retrieval> awaitRetrievals(String tenantId, List<String> requestIds) {
        Set<String> wanted = Set.copyOf(requestIds);
        Instant deadline = clock.instant().plus(requestWait);
        while (true) {
            List<Retrieval> rows = retrievals.byRequests(tenantId, wanted);
            Set<String> found = rows.stream().map(Retrieval::requestId).collect(Collectors.toSet());
            if (found.containsAll(wanted)) {
                return rows;
            }
            if (!clock.instant().isBefore(deadline)) {
                Set<String> missing = new LinkedHashSet<>(requestIds);
                missing.removeAll(found);
                throw new LedgerException(Code.UNKNOWN_REQUEST, "Unknown retrievals: " + missing);
            }
            try {
                Thread.sleep(POLL);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LedgerException(Code.UNKNOWN_REQUEST, "Interrupted while waiting for retrievals", e);
            }
        }
    }

    private void publish(CallerContext caller, Answer answer, String type) {
        Caller who = new Caller(caller.tenantId(), caller.subjectId(), caller.actorId(), caller.clientId(),
                caller.purpose(), caller.sessionId(), caller.tokenId(), caller.scopes().stream().sorted().toList());
        var payload = new AnswerReported(answer.answerId(), answer.reportedAt(), who, answer.requestIds(),
                answer.answerHash(), answer.citedChunkIds(), answer.recipients(), answer.deliveries(),
                answer.citationOutsideRetrieval());
        events.publish(Topics.ANSWER_REPORTED, EventEnvelope.of(type, caller.tenantId(), null, payload,
                clock.instant()));
    }
}
