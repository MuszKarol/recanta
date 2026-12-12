package io.github.muszkarol.recanta.ledger.answer;

import static io.github.muszkarol.recanta.ledger.retrieval.LedgerFixtures.NOW;
import static io.github.muszkarol.recanta.ledger.retrieval.LedgerFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.crypto.LocalContentCipher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import io.github.muszkarol.recanta.ledger.LedgerException;
import io.github.muszkarol.recanta.ledger.content.AnswerContent;
import io.github.muszkarol.recanta.ledger.content.AnswerContents;
import io.github.muszkarol.recanta.ledger.content.MemoryContents;
import io.github.muszkarol.recanta.ledger.receipt.LocalEd25519Signer;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptIssuer;
import io.github.muszkarol.recanta.ledger.retrieval.MemoryRetrievals;
import io.github.muszkarol.recanta.ledger.retrieval.RetrievalProjection;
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
    private final MemoryRetrievals retrievals = new MemoryRetrievals();
    private final MemoryAnswers answers = new MemoryAnswers();
    private final LocalEd25519Signer signer = LocalEd25519Signer.generate("test-1");
    private final ReceiptIssuer receipts = new ReceiptIssuer(signer, JsonMapper.builder().build());
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final MemoryContents contentRows = new MemoryContents();
    private final AnswerContents contents = new AnswerContents(contentRows, answers,
            new LocalContentCipher(new byte[32], "test"), event -> { },
            new AnswerContents.Settings(Set.of("acme"), Duration.ofDays(30), 8000, 32000), clock);
    private final AnswerService service = new AnswerService(answers, retrievals, receipts, contents,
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
        new RetrievalProjection(retrievals).onUsage(retrieved("evt_1", "req_1", "chk_1", "chk_2"));
    }

    @Test
    void publishesCitationsAndReturnsVerifiableReceipt() {
        AnswerReceipt receipt = service.report(caller("anna", "support-bot"), report(List.of("req_1"),
                List.of("chk_2")));

        assertThat(receipt.citationOutsideRetrieval()).isFalse();
        assertThat(receipts.verify(receipt.receipt(), signer.publicKey()).sub()).isEqualTo(receipt.answerId());
        assertThat(events).singleElement().satisfies(e -> assertThat(e.type()).isEqualTo("answer.reported"));
        var event = (AnswerReported) events.getFirst().payload();
        assertThat(event.answerId()).isEqualTo(receipt.answerId());
        assertThat(event.requestIds()).containsExactly("req_1");
        assertThat(event.citedChunkIds()).containsExactly("chk_2");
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
        assertThat(events).hasSize(1);
    }

    @Test
    void rejectsForeignOrUnknownRetrievals() {
        assertThatThrownBy(() -> service.report(caller("bob", "support-bot"), report(List.of("req_1"), List.of())))
                .isInstanceOf(LedgerException.class)
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.NOT_OWNER);
        assertThatThrownBy(() -> service.report(caller("anna", "other-bot"), report(List.of("req_1"), List.of())))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.NOT_OWNER);
        assertThatThrownBy(() -> service.report(caller("anna", "support-bot"), report(List.of("req_x"), List.of())))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.UNKNOWN_REQUEST);
        var noScope = new CallerContext("acme", "anna", "support-bot", "support-bot", null, null, null, Set.of());
        assertThatThrownBy(() -> service.report(noScope, report(List.of("req_1"), List.of())))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.FORBIDDEN);
    }

    @Test
    void addsDeliveriesForTheOwningAgentOnly() {
        AnswerReceipt receipt = service.report(caller("anna", "support-bot"), report(List.of("req_1"), List.of()));
        Delivery email = new Delivery(DeliveryChannel.EMAIL, "mailto:customer@example.com", "customer-42", NOW);

        service.addDelivery(caller("anna", "support-bot"), receipt.answerId(), email);

        assertThat(answers.answers.get(receipt.answerId()).deliveries()).hasSize(2);
        assertThat(events.getLast().type()).isEqualTo("answer.delivery_added");
        assertThatThrownBy(() -> service.addDelivery(caller("anna", "other-bot"), receipt.answerId(), email))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.NOT_FOUND);
    }

    @Test
    void storesContentOfTenantsThatEnabledItAndReportsItInTheReceipt() {
        String text = "Przysługuje 26 dni urlopu.";
        AnswerReport withContent = new AnswerReport(List.of("req_1"), sha256(text), List.of("chk_1"), List.of(),
                List.of(), new AnswerContent("Ile dni urlopu?", text));

        AnswerReceipt receipt = service.report(caller("anna", "support-bot"), withContent);
        AnswerReceipt again = service.report(caller("anna", "support-bot"), withContent);

        assertThat(receipt.contentStored()).isTrue();
        assertThat(again.contentStored()).isTrue();
        assertThat(contentRows.rows).containsOnlyKeys(receipt.answerId());
        assertThat(service.report(caller("anna", "support-bot"), report(List.of("req_1"), List.of()))
                .contentStored()).isFalse();
    }

    @Test
    void refusesContentBeforeAnythingIsStored() {
        AnswerReport mismatch = new AnswerReport(List.of("req_1"), HASH, List.of(), List.of(), List.of(),
                new AnswerContent(null, "not the hashed text"));

        assertThatThrownBy(() -> service.report(caller("anna", "support-bot"), mismatch))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.INVALID);
        assertThat(answers.answers).isEmpty();
        assertThat(events).isEmpty();
    }

    private static String sha256(String text) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
