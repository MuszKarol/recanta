package com.recanta.agents;

import com.recanta.agents.adapter.persistence.JdbcAgentStore;
import com.recanta.agents.application.AgentService;
import com.recanta.agents.domain.WebhookPolicy;
import com.recanta.commons.audit.AuditClient;
import com.recanta.commons.events.DomainEventPublisher;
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
