package io.github.muszkarol.recanta.ledger.it;

import static io.github.muszkarol.recanta.ledger.retrieval.LedgerFixtures.NOW;
import static io.github.muszkarol.recanta.ledger.retrieval.LedgerFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import io.github.muszkarol.recanta.ledger.answer.Answer;
import io.github.muszkarol.recanta.ledger.answer.JdbcAnswerStore;
import io.github.muszkarol.recanta.ledger.content.JdbcContentStore;
import io.github.muszkarol.recanta.ledger.content.SealedContent;
import io.github.muszkarol.recanta.ledger.retrieval.JdbcRetrievalStore;
import io.github.muszkarol.recanta.ledger.retrieval.Retrieval;
import io.github.muszkarol.recanta.ledger.retrieval.RetrievalProjection;
import java.time.Duration;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class LedgerPersistenceIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcClient jdbc;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
    }

    @Test
    void storesAnswersWithRecipientsAndDeliveries() {
        var answers = new JdbcAnswerStore(jdbc);
        Delivery ticket = new Delivery(DeliveryChannel.TICKET, "https://desk.example/t/42", "customer-42", NOW);
        answers.insert(new Answer("ans_it_1", "acme", "anna", "support-bot", "e".repeat(64), List.of("req_1"),
                List.of("chk_1"), false, List.of(new Recipient("customer-42", RecipientType.EXTERNAL)),
                List.of(ticket), "jws", NOW));
        answers.addDelivery("ans_it_1", new Delivery(DeliveryChannel.EMAIL, "mailto:c@example.com", "customer-42",
                NOW));

        Answer loaded = answers.findByHash("acme", "support-bot", "e".repeat(64)).orElseThrow();
        assertThat(loaded.deliveries()).extracting(Delivery::channel)
                .containsExactly(DeliveryChannel.TICKET, DeliveryChannel.EMAIL);
        assertThat(loaded.recipients()).singleElement().satisfies(r -> assertThat(r.subjectId()).isEqualTo("customer-42"));
    }

    @Test
    void keepsRetrievalsUntilTheyPassRetention() {
        var store = new JdbcRetrievalStore(jdbc);
        var projection = new RetrievalProjection(store);
        projection.onUsage(retrieved("evt_it_1", "req_it_1", "chk_1", "chk_2"));
        projection.onUsage(retrieved("evt_it_1", "req_it_1", "chk_1", "chk_2"));
        projection.onUsage(retrieved("evt_it_2", "req_it_2"));

        assertThat(store.byRequests("acme", List.of("req_it_1", "req_it_2"))).extracting(Retrieval::chunkId)
                .containsExactlyInAnyOrder("chk_1", "chk_2", null);
        assertThat(store.byRequests("other", List.of("req_it_1"))).isEmpty();
        assertThat(store.purgeBefore(NOW.plus(Duration.ofMinutes(1)))).isEqualTo(3);
    }

    @Test
    void keepsContentOfAnAnswerUntilItExpires() {
        new JdbcAnswerStore(jdbc).insert(new Answer("ans_it_2", "acme", "anna", "support-bot", "c".repeat(64),
                List.of("req_1"), List.of(), false, List.of(), List.of(), "jws", NOW));
        var store = new JdbcContentStore(jdbc);
        store.insert(new SealedContent("ans_it_2", "acme", null, "local:v1:xyz", "support", "anna", NOW,
                NOW.plus(Duration.ofDays(1))));
        store.insert(new SealedContent("ans_it_2", "acme", "q", "other", null, null, NOW, NOW.plus(Duration.ofDays(2))));

        assertThat(store.find("acme", "ans_it_2", NOW)).get().satisfies(c -> {
            assertThat(c.questionCiphertext()).isNull();
            assertThat(c.answerCiphertext()).isEqualTo("local:v1:xyz");
            assertThat(c.purpose()).isEqualTo("support");
            assertThat(c.onBehalfOf()).isEqualTo("anna");
        });
        assertThat(store.find("other", "ans_it_2", NOW)).isEmpty();
        assertThat(store.find("acme", "ans_it_2", NOW.plus(Duration.ofDays(1)))).isEmpty();
        assertThat(store.purgeExpired(NOW.plus(Duration.ofDays(1)))).isEqualTo(1);
    }
}
