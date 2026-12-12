package io.github.muszkarol.recanta.steward.remediation;

import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** {@code GET /internal/recalls/{id}/remediation-inputs} on recall-service. */
public class RecallInputsClient implements RemediationPorts.RecallInputs {

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public RecallInputsClient(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public RemediationPorts.Inputs inputs(String tenantId, String recallId) {
        try {
            RemediationPorts.Inputs inputs = http.get()
                    .uri("/internal/recalls/{id}/remediation-inputs", recallId)
                    .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                            registrationForTenant.apply(tenantId)))
                    .retrieve().body(RemediationPorts.Inputs.class);
            if (inputs == null) {
                throw new IllegalStateException("recall-service returned no remediation inputs");
            }
            return inputs;
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            if (status == HttpStatus.CONFLICT.value() || status == HttpStatus.NOT_FOUND.value()) {
                throw new RemediationPorts.NotRemediable(problem(e));
            }
            throw e;
        }
    }

    private static String problem(HttpClientErrorException e) {
        String body = e.getResponseBodyAsString();
        int detail = body.indexOf("\"detail\":\"");
        if (detail >= 0) {
            int end = body.indexOf('"', detail + 10);
            if (end > detail) {
                return body.substring(detail + 10, end);
            }
        }
        return "recall-service answered " + e.getStatusCode().value();
    }
}
