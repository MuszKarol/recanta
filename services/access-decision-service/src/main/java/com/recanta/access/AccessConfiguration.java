package com.recanta.access;

import com.recanta.access.adapter.policy.OpaPolicyEngine;
import com.recanta.access.application.AccessDecisions;
import com.recanta.access.application.AccessProjection;
import com.recanta.access.application.SpaceCache;
import com.recanta.access.application.port.AccessState;
import com.recanta.access.application.port.PolicyEngine;
import com.recanta.access.application.port.RelationGraph;
import com.recanta.commons.audit.AuditClient;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class AccessConfiguration {

    @Bean
    SpaceCache spaceCache(AccessProperties properties, Clock clock) {
        return new SpaceCache(properties.cacheTtl(), clock);
    }

    @Bean
    PolicyEngine policyEngine(RestClient.Builder builder, AccessProperties properties) {
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(properties.opaTimeout());
        requests.setReadTimeout(properties.opaTimeout());
        return new OpaPolicyEngine(builder.clone().baseUrl(properties.opaUrl()).requestFactory(requests).build());
    }

    @Bean
    AccessDecisions accessDecisions(RelationGraph graph, AccessState state, PolicyEngine policy, SpaceCache cache,
            AuditClient audit, Clock clock) {
        return new AccessDecisions(graph, state, policy, cache, audit, clock);
    }

    @Bean
    AccessProjection accessProjection(AccessState state, SpaceCache cache) {
        return new AccessProjection(state, cache);
    }
}
