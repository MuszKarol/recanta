package io.github.muszkarol.recanta.commons.models;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

/** A model-gateway client with client-credentials tokens, for services that set {@code recanta.model-gateway.url}. */
@AutoConfiguration
@ConditionalOnClass(OAuth2AuthorizedClientManager.class)
@ConditionalOnProperty("recanta.model-gateway.url")
@EnableConfigurationProperties(ModelGatewayProperties.class)
public class ModelGatewayAutoConfiguration {

    private static final Authentication SERVICE = new AnonymousAuthenticationToken("service", "service",
            AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    @Bean
    @ConditionalOnMissingBean
    ModelGatewayClient modelGatewayClient(ModelGatewayProperties props, ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService clients, ObjectProvider<RestClient.Builder> builders) {
        // Works outside HTTP requests too, for example in Kafka listeners.
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
        var tokens = new OAuth2ClientHttpRequestInterceptor(manager);
        tokens.setPrincipalResolver(request -> SERVICE);
        RestClient http = builders.getIfAvailable(RestClient::builder).clone().baseUrl(props.url().toString()).requestInterceptor(tokens)
                .defaultRequest(r -> r.attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                        props.clientRegistration())))
                .build();
        return new ModelGatewayClient(http);
    }
}
