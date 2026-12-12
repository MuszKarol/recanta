package io.github.muszkarol.recanta.recall;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.recall.adapter.out.ledger.LedgerAnswerContents;
import io.github.muszkarol.recanta.recall.adapter.out.lineage.LineageImpactClient;
import io.github.muszkarol.recanta.recall.adapter.out.notify.KeycloakRecipientDirectory;
import io.github.muszkarol.recanta.recall.adapter.out.notify.NoRecipientDirectory;
import io.github.muszkarol.recanta.recall.adapter.out.notify.NotificationServiceClient;
import io.github.muszkarol.recanta.recall.adapter.out.notify.SmtpMailer;
import io.github.muszkarol.recanta.recall.adapter.out.persistence.JdbcRecallRepository;
import io.github.muszkarol.recanta.recall.adapter.out.steward.StewardCorrections;
import io.github.muszkarol.recanta.recall.application.DirectNotificationDelivery;
import io.github.muszkarol.recanta.recall.application.NotificationOutcomes;
import io.github.muszkarol.recanta.recall.application.NotificationReads;
import io.github.muszkarol.recanta.recall.application.NotificationTemplates;
import io.github.muszkarol.recanta.recall.application.QueuedNotificationDelivery;
import io.github.muszkarol.recanta.recall.application.ReadLinks;
import io.github.muszkarol.recanta.recall.application.RecallReviews;
import io.github.muszkarol.recanta.recall.application.RecallService;
import io.github.muszkarol.recanta.recall.application.RecallSettings;
import io.github.muszkarol.recanta.recall.application.RecallSteps;
import io.github.muszkarol.recanta.recall.application.RemediationCorrections;
import io.github.muszkarol.recanta.recall.application.RemediationInputs;
import io.github.muszkarol.recanta.recall.application.RevocationFeed;
import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.application.port.out.Mailer;
import io.github.muszkarol.recanta.recall.application.port.out.NotificationDelivery;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.application.port.out.RecallWorkflows;
import io.github.muszkarol.recanta.recall.application.port.out.RecipientDirectory;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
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
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class RecallConfiguration {

    /** Outgoing calls act as the service itself, never as the user of the current request. */
    private static final Authentication SERVICE = new AnonymousAuthenticationToken("recall-service",
            "recall-service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    @Bean
    RecallRepository recallRepository(JdbcClient jdbc, JsonMapper json) {
        return new JdbcRecallRepository(jdbc, json);
    }

    @Bean
    OAuth2AuthorizedClientManager serviceClientManager(ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService clients) {
        return new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
    }

    @Bean
    ImpactClient impactClient(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            RecallProperties props) {
        RestClient http = builder.clone().baseUrl(props.lineage().url())
                .requestInterceptor(serviceTokens(manager)).build();
        return new LineageImpactClient(http, props.lineage()::registrationFor);
    }

    @Bean
    RecipientDirectory recipientDirectory(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            RecallProperties props) {
        RecallProperties.Directory directory = props.directory();
        if (!directory.enabled()) {
            return new NoRecipientDirectory();
        }
        RestClient admin = builder.clone().baseUrl(directory.url())
                .requestInterceptor(serviceTokens(manager))
                .defaultRequest(r -> r.attributes(
                        RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                                directory.clientRegistration())))
                .build();
        return new KeycloakRecipientDirectory(admin, directory.realm());
    }

    @Bean
    Mailer mailer(JavaMailSender sender, RecallProperties props) {
        return new SmtpMailer(sender, props.mailFrom());
    }

    @Bean
    NotificationTemplates notificationTemplates() {
        Map<RecallType, String> texts = new EnumMap<>(RecallType.class);
        for (RecallType type : RecallType.values()) {
            texts.put(type, read("templates/" + type.name() + ".txt"));
        }
        return new NotificationTemplates(texts::get);
    }

    @Bean
    ReadLinks readLinks(RecallProperties props) {
        return new ReadLinks(props.readLinkSecret(), props.publicUrl());
    }

    @Bean
    RecallSettings recallSettings(RecallProperties props) {
        return new RecallSettings(props.ackDeadlines(), props.reminderAfter(), props.dpoEmail(), props.publicUrl());
    }

    @Bean
    NotificationDelivery notificationDelivery(RecallProperties props, NotificationTemplates templates,
            ReadLinks links, Mailer mailer, DomainEventPublisher events, RestClient.Builder builder,
            OAuth2AuthorizedClientManager manager, Clock clock) {
        RecallProperties.Notifications notifications = props.notifications();
        if (notifications.delivery() == RecallProperties.Delivery.DIRECT) {
            return new DirectNotificationDelivery(templates, links, mailer);
        }
        if (notifications.url() == null || notifications.url().isBlank()) {
            throw new IllegalStateException("recanta.recall.notifications.url (NOTIFICATION_URL) is required");
        }
        RestClient http = builder.clone().baseUrl(notifications.url()).requestInterceptor(serviceTokens(manager))
                .build();
        return new QueuedNotificationDelivery(events,
                new NotificationServiceClient(http, notifications::registrationFor), clock);
    }

    @Bean
    NotificationOutcomes notificationOutcomes(RecallRepository recalls, AuditClient audit) {
        return new NotificationOutcomes(recalls, audit);
    }

    @Bean
    RecallReviews recallReviews(DomainEventPublisher events) {
        return new RecallReviews(events);
    }

    @Bean
    RecallSteps recallSteps(RecallRepository recalls, ImpactClient impact, DomainEventPublisher events,
            AuditClient audit, RecipientDirectory directory, Mailer mailer, NotificationDelivery delivery,
            RecallSettings settings, RecallReviews reviews) {
        return new RecallSteps(recalls, impact, events, audit, directory, mailer, delivery, settings, reviews);
    }

    @Bean
    RecallService recallService(RecallRepository recalls, ImpactClient impact, RecallWorkflows workflows,
            Relations relations, DomainEventPublisher events, AuditClient audit, NotificationDelivery delivery,
            RecallReviews reviews, Clock clock) {
        return new RecallService(recalls, impact, workflows, relations, events, audit, delivery, reviews, clock);
    }

    @Bean
    RevocationFeed revocationFeed(RecallRepository recalls, RecallWorkflows workflows, DomainEventPublisher events,
            AuditClient audit, Clock clock, RecallProperties props) {
        return new RevocationFeed(recalls, workflows, events, audit, clock, props.revocationPageSize());
    }

    @Bean
    NotificationReads notificationReads(RecallRepository recalls, ReadLinks links, AuditClient audit, Clock clock) {
        return new NotificationReads(recalls, links, audit, clock);
    }

    @Bean
    @ConditionalOnExpression("'${recanta.recall.remediation.ledger-url:}' != ''")
    RemediationInputs remediationInputs(RecallRepository recalls, ImpactClient impact, AuditClient audit,
            RestClient.Builder builder, OAuth2AuthorizedClientManager manager, RecallProperties props, Clock clock) {
        RecallProperties.Remediation remediation = props.remediation();
        RestClient http = builder.clone().baseUrl(remediation.ledgerUrl()).requestInterceptor(serviceTokens(manager))
                .build();
        return new RemediationInputs(recalls, impact, new LedgerAnswerContents(http, remediation::registrationFor),
                audit, remediation.maxAnswers(), clock);
    }

    @Bean
    @ConditionalOnExpression("'${recanta.recall.remediation.steward-url:}' != ''")
    RemediationCorrections remediationCorrections(RecallRepository recalls, NotificationDelivery delivery,
            AuditClient audit, TransactionOperations tx, RestClient.Builder builder,
            OAuth2AuthorizedClientManager manager, RecallProperties props, Clock clock) {
        RecallProperties.Remediation remediation = props.remediation();
        RestClient http = builder.clone().baseUrl(remediation.stewardUrl())
                .requestInterceptor(serviceTokens(manager)).build();
        return new RemediationCorrections(recalls, new StewardCorrections(http, remediation::registrationFor),
                delivery, audit, tx, clock);
    }

    private static OAuth2ClientHttpRequestInterceptor serviceTokens(OAuth2AuthorizedClientManager manager) {
        var interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
        interceptor.setPrincipalResolver(request -> SERVICE);
        return interceptor;
    }

    private static String read(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing notification template " + path, e);
        }
    }
}
