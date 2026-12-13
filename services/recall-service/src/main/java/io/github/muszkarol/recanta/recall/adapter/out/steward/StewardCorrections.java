package io.github.muszkarol.recanta.recall.adapter.out.steward;

import io.github.muszkarol.recanta.recall.application.port.out.Corrections;
import java.util.function.Function;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

/** {@code GET /internal/steward/remediations/{runId}/corrections} with a client credentials token of the tenant. */
public class StewardCorrections implements Corrections {

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public StewardCorrections(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public Approved approved(String tenantId, String runId) {
        Approved approved = http.get().uri("/internal/steward/remediations/{runId}/corrections", runId)
                .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                        registrationForTenant.apply(tenantId)))
                .retrieve().body(Approved.class);
        if (approved == null) {
            throw new IllegalStateException("Empty corrections for remediation " + runId);
        }
        return approved;
    }
}
