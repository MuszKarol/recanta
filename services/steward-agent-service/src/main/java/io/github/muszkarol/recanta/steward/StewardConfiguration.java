package io.github.muszkarol.recanta.steward;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.steward.classify.ChangeClassifier;
import io.github.muszkarol.recanta.steward.classify.GatewayModelJudge;
import io.github.muszkarol.recanta.steward.proposal.ChangeReviews;
import io.github.muszkarol.recanta.steward.proposal.LineageReachClient;
import io.github.muszkarol.recanta.steward.proposal.ProactiveRecall;
import io.github.muszkarol.recanta.steward.proposal.RecallServiceClient;
import io.github.muszkarol.recanta.steward.screening.GatewayScreeningModel;
import io.github.muszkarol.recanta.steward.screening.Screener;
import io.github.muszkarol.recanta.steward.text.VersionTexts;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class StewardConfiguration {

    private static final Authentication SERVICE = new AnonymousAuthenticationToken("steward-agent",
            "steward-agent", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    @Bean
    OAuth2AuthorizedClientManager serviceClientManager(ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService clients) {
        return new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
    }

    @Bean
    ChangeClassifier changeClassifier(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            StewardProperties props, JsonMapper json) {
        StewardProperties.Models models = props.models();
        RestClient http = builder.clone().baseUrl(models.url())
                .requestInterceptor(serviceTokens(manager))
                .defaultRequest(r -> r.attributes(
                        RequestAttributeClientRegistrationIdResolver.clientRegistrationId(models.clientRegistration())))
                .build();
        return new ChangeClassifier(new GatewayModelJudge(http, models.model(), json), props.maxChangesForModel());
    }

    @Bean
    ProactiveRecall proactiveRecall(VersionTexts texts, ObjectStorage storage, ChangeClassifier classifier,
            RestClient.Builder builder, OAuth2AuthorizedClientManager manager, ChangeReviews reviews,
            StewardProperties props, Clock clock) {
        RestClient lineage = builder.clone().baseUrl(props.lineage().url())
                .requestInterceptor(serviceTokens(manager)).build();
        RestClient recall = builder.clone().baseUrl(props.recall().url())
                .requestInterceptor(serviceTokens(manager)).build();
        return new ProactiveRecall(texts, storage, classifier,
                new LineageReachClient(lineage, props.lineage()::registrationFor),
                new RecallServiceClient(recall, props.recall()::registrationFor), reviews, props.reachWindow(),
                clock);
    }

    @Bean
    @ConditionalOnProperty(name = "recanta.steward.screening.enabled", havingValue = "true")
    Screener screener(ObjectStorage storage, RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            DomainEventPublisher events, AuditClient audit, TransactionOperations tx, StewardProperties props,
            JsonMapper json, Clock clock) {
        StewardProperties.Models models = props.models();
        RestClient http = builder.clone().baseUrl(models.url())
                .requestInterceptor(serviceTokens(manager))
                .defaultRequest(r -> r.attributes(
                        RequestAttributeClientRegistrationIdResolver.clientRegistrationId(models.clientRegistration())))
                .build();
        StewardProperties.Screening s = props.screening();
        return new Screener(storage, new GatewayScreeningModel(http, models.model(), json), events, audit, tx,
                new Screener.Settings(s.windowChars(), s.maxWindows(), s.metadataChars(), s.maxSpans()), clock);
    }

    private static OAuth2ClientHttpRequestInterceptor serviceTokens(OAuth2AuthorizedClientManager manager) {
        var interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
        interceptor.setPrincipalResolver(request -> SERVICE);
        return interceptor;
    }
}
