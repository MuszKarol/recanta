package io.github.muszkarol.recanta.steward.remediation;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.crypto.ContentCipher;
import io.github.muszkarol.recanta.commons.crypto.LocalContentCipher;
import io.github.muszkarol.recanta.commons.crypto.OpenBaoContentCipher;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.steward.StewardProperties;
import java.time.Clock;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "recanta.steward.remediation.enabled", havingValue = "true")
class RemediationConfiguration {

    @Bean
    ContentCipher remediationCipher(StewardProperties props, RestClient.Builder builder) {
        StewardProperties.Remediation r = props.remediation();
        StewardProperties.OpenBao bao = r.openbao();
        if (bao != null && bao.enabled()) {
            return new OpenBaoContentCipher(builder.clone().baseUrl(bao.url())
                    .defaultHeader("X-Vault-Token", bao.token() == null ? "" : bao.token()).build(),
                    bao.keyPrefix() == null ? "recanta-remediation-" : bao.keyPrefix());
        }
        if (r.contentKey() == null || r.contentKey().isBlank()) {
            throw new IllegalStateException("Remediation stores answers encrypted: set "
                    + "recanta.steward.remediation.content-key or recanta.steward.remediation.openbao.url");
        }
        return LocalContentCipher.fromBase64(r.contentKey(), "remediation");
    }

    @Bean
    Remediations remediations(JdbcClient jdbc, ContentCipher cipher, DomainEventPublisher events, AuditClient audit,
            TransactionOperations tx, RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            StewardProperties props, JsonMapper json, Clock clock) {
        StewardProperties.Remediation r = props.remediation();
        if (r.retrievalUrl() == null || r.retrievalUrl().isBlank()) {
            throw new IllegalStateException("recanta.steward.remediation.retrieval-url is required");
        }
        RestClient recall = builder.clone().baseUrl(props.recall().url()).requestInterceptor(serviceTokens(manager))
                .build();
        RestClient retrieval = builder.clone().baseUrl(r.retrievalUrl()).requestInterceptor(serviceTokens(manager))
                .build();
        RestClient models = builder.clone().baseUrl(props.models().url()).requestInterceptor(serviceTokens(manager))
                .defaultRequest(q -> q.attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                        props.models().clientRegistration())))
                .build();
        return new Remediations(new JdbcRemediationStore(jdbc), new RecallInputsClient(recall, r::registrationFor),
                new RetrievalSimulator(retrieval, r::registrationFor, r.topK()),
                new GatewayAnswerWriter(models, props.models().model(), json), cipher, events, audit, tx,
                new Remediations.Settings(new RetryPolicy(Duration.ofMinutes(1), Duration.ofHours(1),
                        r.maxAttempts()), r.lease()),
                clock);
    }

    @Bean
    RemediationWorker remediationWorker(Remediations remediations) {
        return new RemediationWorker(remediations);
    }

    /** Works through due runs one at a time; a second instance takes other runs. */
    static class RemediationWorker {

        private final Remediations remediations;

        RemediationWorker(Remediations remediations) {
            this.remediations = remediations;
        }

        @Scheduled(fixedDelayString = "${recanta.steward.remediation.poll-interval:15s}")
        void work() {
            boolean more;
            do {
                more = remediations.processNext();
            } while (more);
        }
    }

    private static OAuth2ClientHttpRequestInterceptor serviceTokens(OAuth2AuthorizedClientManager manager) {
        var interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
        interceptor.setPrincipalResolver(request -> new AnonymousAuthenticationToken("steward-agent",
                "steward-agent", AuthorityUtils.createAuthorityList("ROLE_SERVICE")));
        return interceptor;
    }
}
