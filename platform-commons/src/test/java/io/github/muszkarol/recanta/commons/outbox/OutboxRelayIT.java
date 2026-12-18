package io.github.muszkarol.recanta.commons.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class OutboxRelayIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    static PGSimpleDataSource dataSource;
    static JdbcClient jdbc;
    static TransactionTemplate tx;

    @SuppressWarnings("unchecked")
    final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);

    @BeforeAll
    static void migrate() {
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/commons").load().migrate();
        jdbc = JdbcClient.create(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @BeforeEach
    void clean() {
        jdbc.sql("TRUNCATE outbox_event, inbox_event RESTART IDENTITY").update();
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(sent());
    }

    private static CompletableFuture<SendResult<String, String>> sent() {
        return CompletableFuture.completedFuture(null);
    }

    private static void pending(String key) {
        row(key, null);
    }

    private static void row(String key, Instant publishedAt) {
        jdbc.sql("""
                INSERT INTO outbox_event (event_id, topic, message_key, payload, created_at, published_at)
                VALUES (:eventId, 'topic', :key, :payload, :created, :published)
                """)
                .param("eventId", "ev_" + key)
                .param("key", key)
                .param("payload", "{\"key\":\"" + key + "\"}")
                .param("created", Timestamp.from(NOW))
                .param("published", publishedAt == null ? null : Timestamp.from(publishedAt))
                .update();
    }

    private static List<String> unpublished() {
        return jdbc.sql("SELECT message_key FROM outbox_event WHERE published_at IS NULL ORDER BY id")
                .query(String.class).list();
    }

    private OutboxRelay relay(int batchSize) {
        return new OutboxRelay(jdbc, kafka, tx, CLOCK, batchSize, Duration.ofSeconds(5));
    }

    @Test
    void shipsEveryPendingRowInOrderAcrossBatches() {
        List.of("a", "b", "c", "d", "e").forEach(OutboxRelayIT::pending);

        relay(2).relay();

        InOrder order = inOrder(kafka);
        for (String key : List.of("a", "b", "c", "d", "e")) {
            order.verify(kafka).send("topic", key, "{\"key\":\"" + key + "\"}");
        }
        assertThat(unpublished()).isEmpty();
        assertThat(jdbc.sql("SELECT DISTINCT published_at FROM outbox_event").query(Timestamp.class).list())
                .containsExactly(Timestamp.from(NOW));
    }

    @Test
    void marksRowsUpToTheFirstFailedSendAndKeepsTheRestForTheNextPoll() {
        List.of("a", "b", "c").forEach(OutboxRelayIT::pending);
        when(kafka.send("topic", "b", "{\"key\":\"b\"}"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        relay(10).relay();
        assertThat(unpublished()).containsExactly("b", "c");

        when(kafka.send("topic", "b", "{\"key\":\"b\"}")).thenReturn(sent());
        relay(10).relay();
        assertThat(unpublished()).isEmpty();
    }

    @Test
    void stopsSendingWhenTheProducerRejectsARecord() {
        List.of("a", "b", "c").forEach(OutboxRelayIT::pending);
        when(kafka.send("topic", "b", "{\"key\":\"b\"}")).thenThrow(new IllegalStateException("metadata timeout"));

        Integer shipped = tx.execute(status -> relay(10).shipBatch());

        assertThat(shipped).isEqualTo(1);
        assertThat(unpublished()).containsExactly("b", "c");
        verify(kafka, never()).send("topic", "c", "{\"key\":\"c\"}");
    }

    @Test
    void givesUpOnASendThatDoesNotFinishInTime() {
        pending("a");
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(new CompletableFuture<>());
        OutboxRelay relay = new OutboxRelay(jdbc, kafka, tx, CLOCK, 10, Duration.ofMillis(50));

        relay.relay();

        assertThat(unpublished()).containsExactly("a");
    }

    @Test
    void purgesOldPublishedRowsAndInboxEntriesInBatches() {
        for (int i = 0; i < 5; i++) {
            row("old" + i, NOW.minus(Duration.ofDays(8)));
        }
        row("recent", NOW.minus(Duration.ofDays(1)));
        pending("pending");
        for (int i = 0; i < 5; i++) {
            inbox("old" + i, NOW.minus(Duration.ofDays(15)));
        }
        inbox("recent", NOW.minus(Duration.ofDays(13)));

        new OutboxRetention(jdbc, CLOCK, Duration.ofDays(7), Duration.ofDays(14), 2).purge();

        assertThat(jdbc.sql("SELECT message_key FROM outbox_event ORDER BY id").query(String.class).list())
                .containsExactly("recent", "pending");
        assertThat(jdbc.sql("SELECT event_id FROM inbox_event").query(String.class).list())
                .containsExactly("recent");
    }

    private static void inbox(String eventId, Instant processedAt) {
        jdbc.sql("INSERT INTO inbox_event (consumer, event_id, processed_at) VALUES ('c', :id, :at)")
                .param("id", eventId)
                .param("at", Timestamp.from(processedAt))
                .update();
    }
}
