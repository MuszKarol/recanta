package io.github.muszkarol.recanta.steward.proposal;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

/** Dry run in lineage-service: computes and stores an impact report for the old version. */
public class LineageReachClient implements ReachClient {

    record ComputeRequest(@Nullable String recallId, List<String> versionIds, List<String> documentIds,
            List<String> spaceIds, List<String> agentIds, Instant from, @Nullable Instant to) {}

    record Summary(long external, Map<String, Long> exposureCounts) {}

    record Impact(String impactId, Summary summary) {}

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public LineageReachClient(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public Reach reach(String tenantId, String versionId, Instant from) {
        Impact impact = http.post().uri("/api/impact")
                .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                        registrationForTenant.apply(tenantId)))
                .body(new ComputeRequest(null, List.of(versionId), List.of(), List.of(), List.of(), from, null))
                .retrieve().body(Impact.class);
        if (impact == null) {
            throw new IllegalStateException("lineage-service returned no impact report");
        }
        Map<String, Long> counts = impact.summary().exposureCounts();
        long delivered = counts.getOrDefault("DELIVERED", 0L) + counts.getOrDefault("PROPAGATED", 0L);
        return new Reach(impact.impactId(), counts.getOrDefault("CITED", 0L) + delivered, delivered,
                impact.summary().external());
    }
}
