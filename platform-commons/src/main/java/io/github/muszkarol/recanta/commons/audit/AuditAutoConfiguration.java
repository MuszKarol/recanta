package io.github.muszkarol.recanta.commons.audit;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.outbox.OutboxAutoConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Services with an outbox send audit events to audit-service; the rest log them. */
@AutoConfiguration(after = OutboxAutoConfiguration.class)
public class AuditAutoConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.transaction.PlatformTransactionManager")
    @ConditionalOnBean(type = {"io.github.muszkarol.recanta.commons.events.DomainEventPublisher",
            "org.springframework.transaction.PlatformTransactionManager"})
    @ConditionalOnProperty(name = "recanta.audit.publish", matchIfMissing = true)
    static class OutboxAuditConfiguration {

        @Bean
        @ConditionalOnMissingBean
        AuditClient outboxAuditClient(DomainEventPublisher events, PlatformTransactionManager transactions,
                @Value("${spring.application.name:unknown}") String service) {
            return new OutboxAuditClient(events, transactions, service);
        }
    }

    @Bean
    @ConditionalOnMissingBean
    AuditClient auditClient() {
        return new LoggingAuditClient();
    }
}
