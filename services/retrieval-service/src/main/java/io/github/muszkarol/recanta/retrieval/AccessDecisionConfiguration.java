package io.github.muszkarol.recanta.retrieval;

import io.github.muszkarol.recanta.retrieval.adapter.out.access.AccessDecisionClient;
import io.github.muszkarol.recanta.retrieval.application.RemoteAccessResolver;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort;
import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

/** Decisions from access-decision-service, with the service's own client-credentials token. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "recanta.retrieval.access", havingValue = "service")
class AccessDecisionConfiguration {

    static final String REGISTRATION = "access-decision";

    private static final Authentication SERVICE = new AnonymousAuthenticationToken("service", "service",
            AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    @Bean
    AccessDecisionPort accessDecisionPort(RetrievalProperties p, ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService clients, ObjectProvider<RestClient.Builder> builders) {
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
        var tokens = new OAuth2ClientHttpRequestInterceptor(manager);
        tokens.setPrincipalResolver(request -> SERVICE);
        var timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(p.accessDecisionTimeout());
        timeouts.setReadTimeout(p.accessDecisionTimeout());
        RestClient http = builders.getIfAvailable(RestClient::builder).clone()
                .baseUrl(p.accessDecisionUrl())
                .requestFactory(timeouts)
                .requestInterceptor(tokens)
                .defaultRequest(r -> r.attributes(
                        RequestAttributeClientRegistrationIdResolver.clientRegistrationId(REGISTRATION)))
                .build();
        return new AccessDecisionClient(http);
    }

    @Bean
    RemoteAccessResolver remoteAccessResolver(AccessDecisionPort decisions, ContainmentStore containment) {
        return new RemoteAccessResolver(decisions, containment);
    }
}
