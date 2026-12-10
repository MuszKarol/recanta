package io.github.muszkarol.recanta.compliance;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.compliance.adapter.archive.ObjectStorageArchive;
import io.github.muszkarol.recanta.compliance.adapter.document.DocxReportRenderer;
import io.github.muszkarol.recanta.compliance.adapter.persistence.JdbcComplianceStore;
import io.github.muszkarol.recanta.compliance.adapter.recall.LineageClient;
import io.github.muszkarol.recanta.compliance.adapter.recall.RecallServiceClient;
import io.github.muszkarol.recanta.compliance.application.BreachReports;
import io.github.muszkarol.recanta.compliance.application.CompliancePorts;
import io.github.muszkarol.recanta.compliance.application.Drafter;
import io.github.muszkarol.recanta.compliance.application.EvidencePackage;
import io.github.muszkarol.recanta.compliance.application.FactsBuilder;
import io.github.muszkarol.recanta.compliance.application.TimelineRecorder;
import io.github.muszkarol.recanta.compliance.application.VersionHasher;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class ComplianceConfiguration {

    /** Outgoing calls act as the service itself, never as the user of the current request. */
    private static final Authentication SERVICE = new AnonymousAuthenticationToken("compliance-report-service",
            "compliance-report-service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    @Bean
    JdbcComplianceStore complianceStore(JdbcClient jdbc, JsonMapper json) {
        return new JdbcComplianceStore(jdbc, json);
    }

    @Bean
    OAuth2AuthorizedClientManager serviceClientManager(ClientRegistrationRepository registrations,
            OAuth2AuthorizedClientService clients) {
        return new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
    }

    @Bean
    CompliancePorts.RecallSource recallSource(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            ComplianceProperties props) {
        return new RecallServiceClient(builder.clone().baseUrl(props.recallUrl())
                .requestInterceptor(serviceTokens(manager)).build(), props::registrationFor);
    }

    @Bean
    CompliancePorts.ImpactSource impactSource(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
            ComplianceProperties props) {
        return new LineageClient(builder.clone().baseUrl(props.lineageUrl())
                .requestInterceptor(serviceTokens(manager)).build(), props::registrationFor);
    }

    @Bean
    CompliancePorts.Renderer renderer() {
        return new DocxReportRenderer();
    }

    @Bean
    CompliancePorts.Archive archive(ObjectStorage storage, ComplianceProperties props) {
        return new ObjectStorageArchive(storage, props.archiveBucket());
    }

    @Bean
    VersionHasher versionHasher(JsonMapper json) {
        return new VersionHasher(json);
    }

    @Bean
    FactsBuilder factsBuilder(CompliancePorts.RecallSource recalls, CompliancePorts.ImpactSource impacts,
            JdbcComplianceStore store, ComplianceProperties props) {
        return new FactsBuilder(recalls, impacts, store, props::dpoContactFor);
    }

    @Bean
    TimelineRecorder timelineRecorder(JdbcComplianceStore store) {
        return new TimelineRecorder(store, store);
    }

    @Bean
    Drafter drafter(JdbcComplianceStore store, FactsBuilder facts, VersionHasher hasher, ComplianceProperties p,
            DomainEventPublisher events, AuditClient audit, TransactionTemplate tx, Clock clock) {
        return new Drafter(store, facts, hasher, new RetryPolicy(p.retryInitial(), p.retryMax(), Integer.MAX_VALUE),
                events, audit, tx, clock, p.lease(), p.batchSize());
    }

    @Bean
    BreachReports breachReports(JdbcComplianceStore store, CompliancePorts.ImpactSource impacts,
            CompliancePorts.Renderer renderer, CompliancePorts.Archive archive, FactsBuilder facts, Drafter drafter,
            JsonMapper json, DomainEventPublisher events, Clock clock) {
        return new BreachReports(store, store, store, impacts, renderer, archive, facts, drafter,
                new EvidencePackage(json), events, clock);
    }

    private static OAuth2ClientHttpRequestInterceptor serviceTokens(OAuth2AuthorizedClientManager manager) {
        var interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
        interceptor.setPrincipalResolver(request -> SERVICE);
        return interceptor;
    }
}
