package com.recanta.revocations;

import com.recanta.commons.audit.AuditClient;
import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.commons.retry.RetryPolicy;
import com.recanta.revocations.adapter.http.HttpWebhookTransport;
import com.recanta.revocations.adapter.persistence.JdbcFeedStore;
import com.recanta.revocations.application.DeliveryQueries;
import com.recanta.revocations.application.FeedProjector;
import com.recanta.revocations.application.WebhookDispatcher;
import com.recanta.revocations.application.WebhookSecrets;
import com.recanta.revocations.domain.SecretCipher;
import java.time.Clock;
import java.util.Base64;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class RevocationFeedConfiguration {

    @Bean
    JdbcFeedStore feedStore(JdbcClient jdbc) {
        return new JdbcFeedStore(jdbc);
    }

    @Bean
    SecretCipher secretCipher(RevocationFeedProperties props) {
        if (props.secretKey() == null || props.secretKey().isBlank()) {
            throw new IllegalStateException("recanta.revocations.secret-key (WEBHOOK_SECRET_KEY) is required");
        }
        return new SecretCipher(Base64.getDecoder().decode(props.secretKey().trim()));
    }

    @Bean
    FeedProjector feedProjector(JdbcFeedStore store, JsonMapper json, Clock clock) {
        return new FeedProjector(store, store, json, clock);
    }

    @Bean
    WebhookDispatcher webhookDispatcher(JdbcFeedStore store, SecretCipher cipher, RevocationFeedProperties p,
            DomainEventPublisher events, AuditClient audit, TransactionTemplate tx, Clock clock) {
        return new WebhookDispatcher(store, store, cipher, new HttpWebhookTransport(p.timeout()),
                new RetryPolicy(p.retryInitial(), p.retryMax(), p.maxAttempts()), events, audit, tx, clock,
                p.lease(), p.batchSize());
    }

    @Bean
    WebhookSecrets webhookSecrets(JdbcFeedStore store, SecretCipher cipher, AuditClient audit, Clock clock,
            RevocationFeedProperties p) {
        return new WebhookSecrets(store, store, cipher, audit, clock, p.secretGrace());
    }

    @Bean
    DeliveryQueries deliveryQueries(JdbcFeedStore store, RevocationFeedProperties p) {
        return new DeliveryQueries(store, p.historySize());
    }
}
