package io.github.muszkarol.recanta.agents;

import io.github.muszkarol.recanta.agents.adapter.persistence.JdbcAgentStore;
import io.github.muszkarol.recanta.agents.application.AgentService;
import io.github.muszkarol.recanta.agents.domain.WebhookPolicy;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class AgentRegistryConfiguration {

    @Bean
    AgentService agentService(JdbcClient jdbc, AgentRegistryProperties props, DomainEventPublisher events,
            AuditClient audit, Clock clock) {
        return new AgentService(new JdbcAgentStore(jdbc), new WebhookPolicy(props.webhookHosts(),
                props.insecureHosts()), events, audit, clock);
    }
}
