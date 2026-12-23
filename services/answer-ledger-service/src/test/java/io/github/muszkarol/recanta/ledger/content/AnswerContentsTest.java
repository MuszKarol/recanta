package io.github.muszkarol.recanta.ledger.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.crypto.LocalContentCipher;
import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.ledger.LedgerException;
import io.github.muszkarol.recanta.ledger.answer.Answer;
import io.github.muszkarol.recanta.ledger.answer.AnswerStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AnswerContentsTest {

    static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");
    static final String ANSWER = "Przysługuje 26 dni urlopu.";

    final MemoryContents store = new MemoryContents();
    final List<AuditEvent> audit = new ArrayList<>();
    final MutableClock clock = new MutableClock(NOW);
    final AnswerStore answers = new AnswerStore() {
        @Override
        public void insert(Answer answer) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Answer> find(String tenantId, String answerId) {
            return Optional.of(new Answer(answerId, tenantId, "anna", "support-bot", "a".repeat(64),
                    List.of("req_1"), List.of("chk_1"), false, List.of(), List.of(), "jws", NOW));
        }

        @Override
        public Optional<Answer> findByHash(String tenantId, String agentId, String answerHash) {
            return Optional.empty();
        }

        @Override
        public void addDelivery(String answerId, Delivery delivery) {
            throw new UnsupportedOperationException();
        }
    };
    final AnswerContents contents = new AnswerContents(store, answers, new LocalContentCipher(new byte[32], "test"),
            audit::add, new AnswerContents.Settings(Set.of("acme"), Duration.ofDays(30), 100, 200), clock);

    static CallerContext caller(String... scopes) {
        return new CallerContext("acme", "service-account-recall-service", null, "recall-service", null, null, null,
                Set.of(scopes));
    }

    @Test
    void storesOnlyCiphertextAndRevealsItWithAPurpose() {
        contents.check("acme", AnswerContents.sha256(ANSWER), new AnswerContent("Ile dni urlopu?", ANSWER));
        contents.store(contents.seal("acme", "ans_1", new AnswerContent("Ile dni urlopu?", ANSWER),
                "customer-support", "anna", NOW));

        SealedContent sealed = store.rows.get("ans_1");
        assertThat(sealed.answerCiphertext()).doesNotContain("urlopu");
        assertThat(sealed.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));

        var revealed = contents.reveal(caller(AnswerContents.REMEDIATION_SCOPE), "ans_1", "recall rec_1");

        assertThat(revealed.question()).isEqualTo("Ile dni urlopu?");
        assertThat(revealed.answer()).isEqualTo(ANSWER);
        assertThat(revealed.subjectId()).isEqualTo("anna");
        assertThat(revealed.agentId()).isEqualTo("support-bot");
        assertThat(revealed.userId()).isEqualTo("anna");
        assertThat(revealed.purpose()).isEqualTo("customer-support");
        assertThat(revealed.citedChunkIds()).containsExactly("chk_1");
        assertThat(audit).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("answer.content.read");
            assertThat(e.decision()).isEqualTo("ALLOW");
            assertThat(e.actorType()).isEqualTo("SYSTEM");
            assertThat(e.attributes()).containsEntry("purpose", "recall rec_1");
        });
    }

    @Test
    void refusesContentOfTenantsThatDoNotStoreIt() {
        assertThatThrownBy(() -> contents.check("globex", AnswerContents.sha256(ANSWER),
                new AnswerContent(null, ANSWER)))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.INVALID);
    }

    @Test
    void refusesAnAnswerThatDoesNotMatchItsHashOrIsTooLong() {
        assertThatThrownBy(() -> contents.check("acme", "0".repeat(64), new AnswerContent(null, ANSWER)))
                .hasMessageContaining("SHA-256");
        String longAnswer = "x".repeat(201);
        assertThatThrownBy(() -> contents.check("acme", AnswerContents.sha256(longAnswer),
                new AnswerContent(null, longAnswer)))
                .hasMessageContaining("too long");
    }

    @Test
    void readsNeedTheScopeAndAPurposeAndAreAuditedWhenMissing() {
        assertThatThrownBy(() -> contents.reveal(caller("recall:read"), "ans_1", "x"))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.FORBIDDEN);
        assertThatThrownBy(() -> contents.reveal(caller(AnswerContents.DPO_SCOPE), "ans_1", " "))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.INVALID);
        assertThatThrownBy(() -> contents.reveal(caller(AnswerContents.DPO_SCOPE), "ans_1", "Art. 15 request"))
                .extracting(e -> ((LedgerException) e).code()).isEqualTo(LedgerException.Code.NOT_FOUND);

        assertThat(audit).singleElement().satisfies(e -> {
            assertThat(e.decision()).isEqualTo("NOT_FOUND");
            assertThat(e.actorType()).isEqualTo("USER");
        });
    }

    @Test
    void contentExpiresAfterRetention() {
        contents.store(contents.seal("acme", "ans_1", new AnswerContent(null, ANSWER), null, null, NOW));

        clock.now = NOW.plus(Duration.ofDays(31));

        assertThat(contents.stored("acme", "ans_1")).isFalse();
        assertThat(contents.purgeExpired()).isEqualTo(1);
        assertThat(store.rows).isEmpty();
    }

    static final class MutableClock extends Clock {
        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
