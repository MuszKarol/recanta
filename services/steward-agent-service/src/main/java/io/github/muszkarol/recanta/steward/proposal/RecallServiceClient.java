package io.github.muszkarol.recanta.steward.proposal;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.RestClient;

public class RecallServiceClient implements RecallClient {

    record Scope(List<String> versionIds, List<String> documentIds, List<String> spaceIds, List<String> agentIds,
            Instant from, @Nullable Instant to) {}

    record OpenRecall(RecallType type, Severity severity, String reason, Scope scope, String replacementVersionId,
            @Nullable Instant awarenessAt) {}

    record Opened(String recallId) {}

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public RecallServiceClient(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public String openOutdated(String tenantId, String oldVersionId, String newVersionId, Severity severity,
            String reason, Instant from) {
        Opened opened = http.post().uri("/api/recalls")
                .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                        registrationForTenant.apply(tenantId)))
                .body(new OpenRecall(RecallType.OUTDATED, severity, reason,
                        new Scope(List.of(oldVersionId), List.of(), List.of(), List.of(), from, null), newVersionId,
                        null))
                .retrieve().body(Opened.class);
        if (opened == null || opened.recallId() == null) {
            throw new IllegalStateException("recall-service returned no recall");
        }
        return opened.recallId();
    }
}
