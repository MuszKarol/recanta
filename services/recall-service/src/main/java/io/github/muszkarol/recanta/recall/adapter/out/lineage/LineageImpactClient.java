package io.github.muszkarol.recanta.recall.adapter.out.lineage;

import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

/**
 * Calls lineage-service with a client credentials token. Tokens carry one tenant, so each tenant maps to its own
 * client registration.
 */
public class LineageImpactClient implements ImpactClient {

    record ComputeRequest(String recallId, List<String> versionIds, List<String> documentIds, List<String> spaceIds,
            List<String> agentIds, @Nullable Instant from, @Nullable Instant to) {}

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public LineageImpactClient(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public Impact compute(String tenantId, String recallId, RecallScope scope) {
        return http.post().uri("/api/impact")
                .attributes(registration(tenantId))
                .body(new ComputeRequest(recallId, scope.versionIds(), scope.documentIds(), scope.spaceIds(),
                        scope.agentIds(), scope.from(), scope.to()))
                .retrieve().body(Impact.class);
    }

    @Override
    public Impact get(String tenantId, String impactId) {
        return http.get().uri("/api/impact/{id}", impactId)
                .attributes(registration(tenantId))
                .retrieve().body(Impact.class);
    }

    @Override
    public ExposurePage exposures(String tenantId, String impactId, @Nullable ExposureLevel minLevel,
            @Nullable String type, int page, int size) {
        return http.get().uri(b -> b.path("/api/impact/{id}/exposures")
                        .queryParamIfPresent("minLevel", Optional.ofNullable(minLevel))
                        .queryParamIfPresent("type", Optional.ofNullable(type))
                        .queryParam("page", page).queryParam("size", size)
                        .build(impactId))
                .attributes(registration(tenantId))
                .retrieve().body(ExposurePage.class);
    }

    private Consumer<Map<String, Object>> registration(String tenantId) {
        return RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                registrationForTenant.apply(tenantId));
    }
}
