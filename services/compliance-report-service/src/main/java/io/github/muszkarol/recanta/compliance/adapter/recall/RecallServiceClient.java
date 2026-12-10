package io.github.muszkarol.recanta.compliance.adapter.recall;

import io.github.muszkarol.recanta.compliance.application.CompliancePorts;
import java.util.function.Function;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

/** Reads recalls from recall-service. Tokens carry one tenant, so each tenant maps to a client registration. */
public class RecallServiceClient implements CompliancePorts.RecallSource {

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public RecallServiceClient(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public RecallView recall(String tenantId, String recallId) {
        return http.get().uri("/api/recalls/{id}", recallId)
                .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                        registrationForTenant.apply(tenantId)))
                .retrieve().body(RecallView.class);
    }
}
