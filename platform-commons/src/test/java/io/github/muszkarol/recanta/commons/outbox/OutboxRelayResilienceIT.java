package io.github.muszkarol.recanta.commons.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What the outbox does when Kafka or Postgres stops answering: nothing is lost and order holds. */
@Tag("integration")
@Tag("extended")
@Testcontainers(disabledWithoutDocker = true)
class OutboxRelayResilienceIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.3.2");

    static PGSimpleDataSource dataSource;
    static JdbcClient jdbc;
    static KafkaTemplate<String, String> kafka;

    private String topic;

    @BeforeAll
    static void connect() {
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setConnectTimeout(2);
        dataSource.setSocketTimeout(3);
        Flyway.configure().dataSource(dataSource).locations("classpath:db/commons").load().migrate();
        jdbc = JdbcClient.create(dataSource);
        kafka = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.MAX_BLOCK_MS_CONFIG, 2_000,
                ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 1_000,
                ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 2_000,
                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true)));
    }

    @BeforeEach
    void freshTopic() {
        topic = "outbox-it-" + UUID.randomUUID();
        jdbc.sql("DELETE FROM outbox_event").update();
    }

    @AfterEach
    void resume() {
        unpause(KAFKA);
        unpause(POSTGRES);
    }

    private static OutboxRelay relay(int batchSize) {
        return new OutboxRelay(jdbc, kafka, new TransactionTemplate(new DataSourceTransactionManager(dataSource)),
                Clock.systemUTC(), batchSize, Duration.ofSeconds(3));
    }

    private void enqueue(int from, int to) {
        for (int i = from; i <= to; i++) {
            jdbc.sql("""
                    INSERT INTO outbox_event (event_id, topic, message_key, payload, created_at)
                    VALUES (:eventId, :topic, 'k', :payload, now())
                    """)
                    .param("eventId", "evt_" + UUID.randomUUID().toString().substring(0, 20))
                    .param("topic", topic).param("payload", "p" + i).update();
        }
    }

    private static long pending() {
        return jdbc.sql("SELECT count(*) FROM outbox_event WHERE published_at IS NULL").query(Long.class).single();
    }

    private List<String> consumed(int expected) {
        try (var consumer = new KafkaConsumer<String, String>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class))) {
            consumer.subscribe(List.of(topic));
            List<String> values = new ArrayList<>();
            long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (values.size() < expected && System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> r : consumer.poll(Duration.ofMillis(500))) {
                    values.add(r.value());
                }
            }
            return values;
        }
    }

    private static List<String> payloads(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(i -> "p" + i).toList();
    }

    private static void pause(GenericContainer<?> c) {
        c.getDockerClient().pauseContainerCmd(c.getContainerId()).exec();
    }

    private static void unpause(GenericContainer<?> c) {
        var state = c.getDockerClient().inspectContainerCmd(c.getContainerId()).exec().getState();
        if (Boolean.TRUE.equals(state.getPaused())) {
            c.getDockerClient().unpauseContainerCmd(c.getContainerId()).exec();
        }
    }

    @Test
    void keepsEventsWhileKafkaIsDownAndShipsThemInOrderOnceItIsBack() {
        OutboxRelay relay = relay(10);
        enqueue(1, 1);
        relay.relay();

        enqueue(2, 6);
        pause(KAFKA);
        assertThatThrownBy(relay::relay).isInstanceOf(IllegalStateException.class);
        assertThat(pending()).isEqualTo(5);

        unpause(KAFKA);
        relay.relay();

        assertThat(pending()).isZero();
        assertThat(consumed(6).stream().distinct()).containsExactlyElementsOf(payloads(1, 6));
    }

    @Test
    void relaysThatShareABacklogSendEveryEventOnce() throws Exception {
        enqueue(1, 300);
        Callable<Void> worker = () -> {
            relay(7).relay();
            return null;
        };

        try (var pool = Executors.newFixedThreadPool(3)) {
            for (var f : pool.invokeAll(List.of(worker, worker, worker))) {
                f.get();
            }
        }

        assertThat(pending()).isZero();
        assertThat(consumed(300)).hasSize(300).doesNotHaveDuplicates()
                .containsExactlyInAnyOrderElementsOf(payloads(1, 300));
    }

    @Test
    void picksUpAgainAfterADatabaseOutage() {
        OutboxRelay relay = relay(10);
        enqueue(1, 3);

        pause(POSTGRES);
        assertThatThrownBy(relay::relay).isInstanceOf(RuntimeException.class);
        unpause(POSTGRES);

        relay.relay();
        assertThat(pending()).isZero();
        assertThat(consumed(3)).containsExactlyElementsOf(payloads(1, 3));
    }
}
