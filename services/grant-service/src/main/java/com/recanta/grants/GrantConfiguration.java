package com.recanta.grants;

import com.recanta.commons.audit.AuditClient;
import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.grants.application.GrantAutomation;
import com.recanta.grants.application.GrantChanges;
import com.recanta.grants.application.GrantReviewDecisions;
import com.recanta.grants.application.GrantReviews;
import com.recanta.grants.application.Grants;
import com.recanta.grants.application.port.out.AccessGraph;
import com.recanta.grants.application.port.out.AgentDirectory;
import com.recanta.grants.application.port.out.GrantRepository;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class GrantConfiguration {

    @Bean
    GrantReviews grantReviews(DomainEventPublisher events, Clock clock) {
        return new GrantReviews(events, clock);
    }

    @Bean
    GrantChanges grantChanges(GrantRepository grants, AccessGraph graph, DomainEventPublisher events,
            AuditClient audit, GrantReviews reviews, Clock clock) {
        return new GrantChanges(grants, graph, events, audit, reviews, clock);
    }

    @Bean
    GrantReviewDecisions grantReviewDecisions(Grants grants, GrantRepository repository, GrantReviews reviews) {
        return new GrantReviewDecisions(grants, repository, reviews);
    }

    @Bean
    Grants grants(GrantRepository grants, AgentDirectory agents, AccessGraph graph, GrantChanges changes,
            GrantProperties properties, Clock clock) {
        return new Grants(grants, agents, graph, changes, Boolean.TRUE.equals(properties.requireRegisteredAgent()),
                clock);
    }

    @Bean
    GrantAutomation grantAutomation(GrantRepository grants, AgentDirectory agents, GrantChanges changes,
            Clock clock) {
        return new GrantAutomation(grants, agents, changes, clock);
    }
}
