package io.github.muszkarol.recanta.compliance.adapter.recall;

import io.github.muszkarol.recanta.compliance.application.CompliancePorts;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

/** Reads stored impact reports from lineage-service; it never computes a new reach. */
public class LineageClient implements CompliancePorts.ImpactSource {

    record Verification(String impactId, boolean valid) {}

    record DataSubjects(String impactId, List<String> tokens) {}

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public LineageClient(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public ImpactView impact(String tenantId, String impactId) {
        return http.get().uri("/api/impact/{id}", impactId).attributes(registration(tenantId))
                .retrieve().body(ImpactView.class);
    }

    @Override
    public boolean verify(String tenantId, String impactId) {
        Verification v = http.get().uri("/api/impact/{id}/verify", impactId).attributes(registration(tenantId))
                .retrieve().body(Verification.class);
        return v != null && v.valid();
    }

    @Override
    public List<String> dataSubjects(String tenantId, String impactId) {
        DataSubjects subjects = http.get().uri("/api/impact/{id}/data-subjects", impactId)
                .attributes(registration(tenantId)).retrieve().body(DataSubjects.class);
        return subjects == null ? List.of() : subjects.tokens();
    }

    private Consumer<Map<String, Object>> registration(String tenantId) {
        return RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                registrationForTenant.apply(tenantId));
    }
}
