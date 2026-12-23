package io.github.muszkarol.recanta.commons.outbox;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventCodec;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration",
        "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration",
        "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"})
public class OutboxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(JsonMapper.class)
    EventCodec eventCodec(JsonMapper mapper) {
        return new EventCodec(mapper);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JdbcClient.class)
    @ConditionalOnBean(JdbcClient.class)
    static class JdbcOutboxConfiguration {

        @Bean
        @ConditionalOnMissingBean(DomainEventPublisher.class)
        JdbcOutboxPublisher jdbcOutboxPublisher(JdbcClient jdbc, EventCodec codec) {
            return new JdbcOutboxPublisher(jdbc, codec);
        }

        @Bean
        @ConditionalOnMissingBean
        InboxDeduplicator inboxDeduplicator(JdbcClient jdbc, Clock clock) {
            return new InboxDeduplicator(jdbc, clock);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JdbcClient.class)
    @ConditionalOnBean(JdbcClient.class)
    @ConditionalOnProperty(name = "recanta.outbox.retention.enabled", matchIfMissing = true)
    @EnableScheduling
    static class OutboxRetentionConfiguration {

        @Bean
        @ConditionalOnMissingBean
        OutboxRetention outboxRetention(JdbcClient jdbc, Clock clock,
                @Value("${recanta.outbox.retention.published:7d}") Duration keepPublished,
                @Value("${recanta.outbox.retention.inbox:14d}") Duration keepInbox,
                @Value("${recanta.outbox.retention.batch-size:1000}") int batchSize) {
            return new OutboxRetention(jdbc, clock, keepPublished, keepInbox, batchSize);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({JdbcClient.class, KafkaTemplate.class})
    @ConditionalOnBean({JdbcClient.class, KafkaTemplate.class})
    @ConditionalOnProperty(name = "recanta.outbox.relay-enabled", matchIfMissing = true)
    @EnableScheduling
    static class OutboxRelayConfiguration {

        @Bean
        @ConditionalOnMissingBean
        OutboxRelay outboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka,
                PlatformTransactionManager txManager, Clock clock,
                @Value("${recanta.outbox.batch-size:100}") int batchSize,
                @Value("${recanta.outbox.send-timeout:10s}") Duration sendTimeout) {
            return new OutboxRelay(jdbc, kafka, new TransactionTemplate(txManager), clock, batchSize, sendTimeout);
        }
    }
}
