package io.github.muszkarol.recanta.trace.it;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.JdbcTraceStore;
import io.github.muszkarol.recanta.trace.chain.TraceRecorder;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
import io.github.muszkarol.recanta.trace.ledger.Answer;
import io.github.muszkarol.recanta.trace.ledger.JdbcAnswerStore;
import java.time.Clock;
import java.time.ZoneOffset;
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
class TracePersistenceIT {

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
    void chainSurvivesTheRoundTripThroughPostgres() {
        var store = new JdbcTraceStore(jdbc, Clock.fixed(NOW, ZoneOffset.UTC));
        var ingest = new UsageIngestService(new TraceRecorder(store, Clock.fixed(NOW, ZoneOffset.UTC)));
        ingest.ingest(retrieved("evt_it_1", "req_it_1", "chk_1", "chk_2"));
        ingest.ingest(retrieved("evt_it_2", "req_it_2", "chk_3"));

        assertThat(new ChainVerifier(store).verify("acme")).satisfies(r -> {
            assertThat(r.intact()).isTrue();
            assertThat(r.checked()).isEqualTo(3);
        });
        assertThat(store.retrievedByRequests("acme", List.of("req_it_1"))).hasSize(2);
        assertThat(store.heads()).singleElement().satisfies(h -> assertThat(h.lastSeq()).isEqualTo(3));

        jdbc.sql("UPDATE knowledge_usage SET subject_id = 'mallory' WHERE seq = 2").update();
        assertThat(new ChainVerifier(store).verify("acme").firstBrokenSeq()).isEqualTo(2L);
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
}
