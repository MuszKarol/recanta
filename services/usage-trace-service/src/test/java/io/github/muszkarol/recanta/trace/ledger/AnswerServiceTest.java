package io.github.muszkarol.recanta.trace.ledger;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import io.github.muszkarol.recanta.trace.TraceException;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.ChainedRecord;
import io.github.muszkarol.recanta.trace.chain.InMemoryTraceStore;
import io.github.muszkarol.recanta.trace.chain.TraceRecorder;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
import io.github.muszkarol.recanta.trace.receipt.LocalEd25519Signer;
import io.github.muszkarol.recanta.trace.receipt.ReceiptIssuer;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

class AnswerServiceTest {

    private static final String HASH = "d".repeat(64);

    static class MemoryAnswers implements AnswerStore {
        final Map<String, Answer> answers = new LinkedHashMap<>();

        @Override
        public void insert(Answer answer) {
            answers.put(answer.answerId(), answer);
        }

        @Override
        public Optional<Answer> find(String tenantId, String answerId) {
            return Optional.ofNullable(answers.get(answerId)).filter(a -> a.tenantId().equals(tenantId));
        }

        @Override
        public Optional<Answer> findByHash(String tenantId, String agentId, String answerHash) {
            return answers.values().stream().filter(a -> a.tenantId().equals(tenantId)
                    && a.agentId().equals(agentId) && a.answerHash().equals(answerHash)).findFirst();
        }

        @Override
        public void addDelivery(String answerId, Delivery delivery) {
            Answer a = answers.get(answerId);
            List<Delivery> deliveries = new ArrayList<>(a.deliveries());
            deliveries.add(delivery);
            answers.put(answerId, new Answer(a.answerId(), a.tenantId(), a.subjectId(), a.agentId(), a.answerHash(),
                    a.requestIds(), a.citedChunkIds(), a.citationOutsideRetrieval(), a.recipients(), deliveries,
                    a.receipt(), a.reportedAt()));
        }
    }

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryTraceStore trace = new InMemoryTraceStore();
    private final TraceRecorder recorder = new TraceRecorder(trace, clock);
    private final MemoryAnswers answers = new MemoryAnswers();
    private final LocalEd25519Signer signer = LocalEd25519Signer.generate("test-1");
    private final ReceiptIssuer receipts = new ReceiptIssuer(signer, JsonMapper.builder().build());
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final AnswerService service = new AnswerService(answers, trace, recorder, receipts,
            (topic, e) -> events.add(e), TransactionOperations.withoutTransaction(), Duration.ZERO, clock);

    private static CallerContext caller(String subject, String agent) {
        return new CallerContext("acme", subject, agent, agent, "customer-support", "sid", "jti",
                Set.of("knowledge:report"));
    }

    private static AnswerReport report(List<String> requests, List<String> cited) {
        return new AnswerReport(requests, HASH, cited, List.of(new Recipient("customer-42", RecipientType.EXTERNAL)),
                List.of(new Delivery(DeliveryChannel.TICKET, "https://desk.example/t/42", "customer-42", NOW)));
    }

    @BeforeEach
    void retrievals() {
        new UsageIngestService(recorder).ingest(retrieved("evt_1", "req_1", "chk_1", "chk_2"));
    }

    @Test
    void recordsCitationsAndReturnsVerifiableReceipt() {
        AnswerReceipt receipt = service.report(caller("anna", "support-bot"), report(List.of("req_1"),
                List.of("chk_2")));

        assertThat(receipt.citationOutsideRetrieval()).isFalse();
        assertThat(receipts.verify(receipt.receipt(), signer.publicKey()).sub()).isEqualTo(receipt.answerId());
        List<ChainedRecord> cited = trace.rows.stream().filter(r -> r.record().type().equals("CITED")).toList();
        assertThat(cited).singleElement().satisfies(r -> {
            assertThat(r.record().chunkId()).isEqualTo("chk_2");
            assertThat(r.record().requestId()).isEqualTo("req_1");
            assertThat(r.record().eventId()).isEqualTo(receipt.answerId());
        });
        assertThat(new ChainVerifier(trace).verify("acme").intact()).isTrue();
        var event = (AnswerReported) events.getFirst().payload();
        assertThat(event.deliveries()).extracting(Delivery::target).containsExactly("https://desk.example/t/42");
    }

    @Test
    void flagsCitationsOutsideRetrievalAndIsIdempotent() {
        AnswerReceipt first = service.report(caller("anna", "support-bot"), report(List.of("req_1"),
                List.of("chk_1", "chk_9")));
        AnswerReceipt again = service.report(caller("anna", "support-bot"), report(List.of("req_1"),
                List.of("chk_1", "chk_9")));

        assertThat(first.citationOutsideRetrieval()).isTrue();
        assertThat(again.answerId()).isEqualTo(first.answerId());
        assertThat(answers.answers).hasSize(1);
        assertThat(trace.rows.stream().filter(r -> r.record().type().equals("CITED"))).hasSize(1);
    }

    @Test
    void rejectsForeignOrUnknownRetrievals() {
        assertThatThrownBy(() -> service.report(caller("bob", "support-bot"), report(List.of("req_1"), List.of())))
                .isInstanceOf(TraceException.class)
                .extracting(e -> ((TraceException) e).code()).isEqualTo(TraceException.Code.NOT_OWNER);
        assertThatThrownBy(() -> service.report(caller("anna", "other-bot"), report(List.of("req_1"), List.of())))
                .extracting(e -> ((TraceException) e).code()).isEqualTo(TraceException.Code.NOT_OWNER);
        assertThatThrownBy(() -> service.report(caller("anna", "support-bot"), report(List.of("req_x"), List.of())))
                .extracting(e -> ((TraceException) e).code()).isEqualTo(TraceException.Code.UNKNOWN_REQUEST);
        var noScope = new CallerContext("acme", "anna", "support-bot", "support-bot", null, null, null, Set.of());
        assertThatThrownBy(() -> service.report(noScope, report(List.of("req_1"), List.of())))
                .extracting(e -> ((TraceException) e).code()).isEqualTo(TraceException.Code.FORBIDDEN);
    }

    @Test
    void addsDeliveriesForTheOwningAgentOnly() {
        AnswerReceipt receipt = service.report(caller("anna", "support-bot"), report(List.of("req_1"), List.of()));
        Delivery email = new Delivery(DeliveryChannel.EMAIL, "mailto:customer@example.com", "customer-42", NOW);

        service.addDelivery(caller("anna", "support-bot"), receipt.answerId(), email);

        assertThat(answers.answers.get(receipt.answerId()).deliveries()).hasSize(2);
        assertThat(events.getLast().type()).isEqualTo("answer.delivery_added");
        assertThatThrownBy(() -> service.addDelivery(caller("anna", "other-bot"), receipt.answerId(), email))
                .extracting(e -> ((TraceException) e).code()).isEqualTo(TraceException.Code.NOT_FOUND);
    }
}
