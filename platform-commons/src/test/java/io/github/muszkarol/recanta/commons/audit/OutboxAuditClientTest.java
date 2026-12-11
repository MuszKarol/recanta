package io.github.muszkarol.recanta.commons.audit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.AuditRecorded;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

class OutboxAuditClientTest {

    private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");

    private final List<Sent> sent = new ArrayList<>();
    private final CountingTransactions transactions = new CountingTransactions();
    private final OutboxAuditClient client = new OutboxAuditClient((topic, event) -> sent.add(new Sent(topic, event,
            TransactionSynchronizationManager.isActualTransactionActive())), transactions, "grant-service");

    record Sent(String topic, EventEnvelope<?> event, boolean inTransaction) {}

    @Test
    void publishesTheEventWithTheServiceName() {
        client.record(new AuditEvent(AT, "acme", "USER", "anna", "grant.approved", "grant", "grt_1", "APPROVED",
                "trace-1", Map.of("agentId", "support-bot")));

        assertThat(sent).singleElement().satisfies(s -> {
            assertThat(s.topic()).isEqualTo(Topics.AUDIT);
            assertThat(s.inTransaction()).isTrue();
            assertThat(s.event().type()).isEqualTo("audit.recorded");
            assertThat(s.event().payload()).isEqualTo(new AuditRecorded("acme", "grant-service", "USER", "anna",
                    "grant.approved", "grant", "grt_1", "APPROVED", "trace-1", Map.of("agentId", "support-bot"), AT));
        });
    }

    @Test
    void fillsAMissingActorWithTheService() {
        client.record(new AuditEvent(AT, "acme", null, null, "grant.expired", null, null, null, null, Map.of()));

        AuditRecorded payload = (AuditRecorded) sent.getFirst().event().payload();
        assertThat(payload.actorType()).isEqualTo("SYSTEM");
        assertThat(payload.actorId()).isEqualTo("grant-service");
        assertThat(payload.resourceId()).isEmpty();
    }

    @Test
    void joinsAWritableTransactionButNotAReadOnlyOne() {
        TransactionTemplate writable = new TransactionTemplate(transactions);
        writable.executeWithoutResult(s -> client.record(event()));
        assertThat(transactions.begun).isEqualTo(1);

        TransactionTemplate readOnly = new TransactionTemplate(transactions);
        readOnly.setReadOnly(true);
        readOnly.executeWithoutResult(s -> client.record(event()));
        assertThat(transactions.begun).isEqualTo(3);
    }

    @Test
    void autoConfigurationPicksTheOutboxWhenThereIsOne() {
        var runner = new ApplicationContextRunner().withConfiguration(
                AutoConfigurations.of(AuditAutoConfiguration.class));

        runner.run(context -> assertThat(context.getBean(AuditClient.class)).isInstanceOf(LoggingAuditClient.class));
        runner.withBean(DomainEventPublisher.class, () -> (topic, event) -> { })
                .withBean(PlatformTransactionManager.class, CountingTransactions::new)
                .run(context -> assertThat(context.getBean(AuditClient.class))
                        .isInstanceOf(OutboxAuditClient.class));
    }

    private static AuditEvent event() {
        return new AuditEvent(AT, "acme", "USER", "anna", "breach_report.viewed", "breach_report", "brr_1", null,
                null, Map.of());
    }

    static class CountingTransactions extends AbstractPlatformTransactionManager {

        int begun;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return TransactionSynchronizationManager.isActualTransactionActive();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            begun++;
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {}

        @Override
        protected void doRollback(DefaultTransactionStatus status) {}

        @Override
        protected Object doSuspend(Object transaction) {
            return transaction;
        }

        @Override
        protected void doResume(Object transaction, Object suspendedResources) {}
    }
}
