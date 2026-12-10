package io.github.muszkarol.recanta.notifications;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.notifications.adapter.channel.EmailSender;
import io.github.muszkarol.recanta.notifications.adapter.channel.SlackSender;
import io.github.muszkarol.recanta.notifications.adapter.channel.TeamsSender;
import io.github.muszkarol.recanta.notifications.adapter.directory.KeycloakDirectory;
import io.github.muszkarol.recanta.notifications.adapter.directory.NoDirectory;
import io.github.muszkarol.recanta.notifications.adapter.persistence.JdbcNotificationStore;
import io.github.muszkarol.recanta.notifications.application.DispatchQueries;
import io.github.muszkarol.recanta.notifications.application.Dispatcher;
import io.github.muszkarol.recanta.notifications.application.NotificationPorts;
import io.github.muszkarol.recanta.notifications.application.ReadReceipts;
import io.github.muszkarol.recanta.notifications.application.RequestIntake;
import io.github.muszkarol.recanta.notifications.application.TemplateService;
import io.github.muszkarol.recanta.notifications.domain.ReadLinks;
import java.net.http.HttpClient;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class NotificationConfiguration {

    /** Outgoing calls act as the service itself, never as the user of the current request. */
    private static final Authentication SERVICE = new AnonymousAuthenticationToken("notification-service",
            "notification-service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    @Bean
    JdbcNotificationStore notificationStore(JdbcClient jdbc, JsonMapper json) {
        return new JdbcNotificationStore(jdbc, json);
    }

    @Bean
    ReadLinks readLinks(NotificationProperties props) {
        return new ReadLinks(props.readLinkSecret(), props.publicUrl());
    }

    @Bean
    OAuth2AuthorizedClientManager serviceClientManager(ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService clients) {
        return new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
    }

    @Bean
    NotificationPorts.Directory directory(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            NotificationProperties props) {
        NotificationProperties.Directory directory = props.directory();
        if (!directory.enabled()) {
            return new NoDirectory();
        }
        var interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
        interceptor.setPrincipalResolver(request -> SERVICE);
        RestClient admin = builder.clone().baseUrl(directory.url()).requestInterceptor(interceptor)
                .defaultRequest(r -> r.attributes(RequestAttributeClientRegistrationIdResolver
                        .clientRegistrationId(directory.clientRegistration())))
                .build();
        return new KeycloakDirectory(admin, directory.realm());
    }

    @Bean
    List<NotificationPorts.ChannelSender> channelSenders(JavaMailSender mail, RestClient.Builder builder,
            NotificationProperties props) {
        List<NotificationPorts.ChannelSender> senders = new ArrayList<>();
        senders.add(new EmailSender(mail, props.mailFrom()));
        JdkClientHttpRequestFactory http = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(props.timeout()).build());
        http.setReadTimeout(props.timeout());
        if (props.slack().enabled()) {
            senders.add(new SlackSender(builder.clone().requestFactory(http).baseUrl(props.slack().url().toString())
                    .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.slack().botToken().trim()).build()));
        }
        if (props.teams().enabled()) {
            senders.add(new TeamsSender(builder.clone().requestFactory(http).build(),
                    tenant -> props.teams().webhooks().get(tenant)));
        }
        return List.copyOf(senders);
    }

    @Bean
    TemplateService templateService(JdbcNotificationStore store, ReadLinks links, AuditClient audit, Clock clock) {
        return new TemplateService(store, links, audit, clock);
    }

    @Bean
    RequestIntake requestIntake(JdbcNotificationStore store, Clock clock) {
        return new RequestIntake(store, clock);
    }

    @Bean
    Dispatcher dispatcher(JdbcNotificationStore store, NotificationPorts.Directory directory,
            List<NotificationPorts.ChannelSender> senders, ReadLinks links, NotificationProperties p,
            DomainEventPublisher events, AuditClient audit, TransactionTemplate tx, Clock clock) {
        return new Dispatcher(store, store, store, directory, senders, p::channelsFor, links,
                new RetryPolicy(p.retryInitial(), p.retryMax(), p.maxAttempts()), events, audit, tx, clock,
                p.lease(), p.batchSize());
    }

    @Bean
    ReadReceipts readReceipts(JdbcNotificationStore store, ReadLinks links, DomainEventPublisher events,
            AuditClient audit, Clock clock) {
        return new ReadReceipts(store, store, links, events, audit, clock);
    }

    @Bean
    DispatchQueries dispatchQueries(JdbcNotificationStore store) {
        return new DispatchQueries(store);
    }
}
