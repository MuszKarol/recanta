package io.github.muszkarol.recanta.access.adapter.policy;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.muszkarol.recanta.access.application.port.PolicyEngine;
import io.github.muszkarol.recanta.access.domain.DenialReason;
import io.github.muszkarol.recanta.access.domain.GrantView;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.PolicyVerdict;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Asks the OPA server for {@code data.recanta.retrieval.decisions}; OPA holds no data, everything is in the input. */
public class OpaPolicyEngine implements PolicyEngine {

    static final String PATH = "/v1/data/recanta/retrieval/decisions";

    private final RestClient http;

    public OpaPolicyEngine(RestClient http) {
        this.http = http;
    }

    record Verdict(@JsonProperty("max_level") int maxLevel, @Nullable String reason) {}

    record Response(@Nullable Map<String, Verdict> result) {}

    @Override
    public Map<String, PolicyVerdict> evaluate(@Nullable String purpose, ModelUse model, List<GrantView> grants,
            Instant now) {
        List<Map<String, Object>> inputGrants = grants.stream().map(g -> {
            Map<String, Object> grant = new LinkedHashMap<>();
            grant.put("id", g.id());
            grant.put("active", g.isActive(now));
            grant.put("purposes", sorted(g.purposes()));
            grant.put("allowed_models", sorted(g.allowedModels()));
            grant.put("max_level", g.maxLevel());
            return grant;
        }).toList();
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("purpose", purpose == null ? "" : purpose);
        Map<String, Object> modelInput = new LinkedHashMap<>();
        modelInput.put("id", model.name() == null ? "" : model.name());
        modelInput.put("hosting", model.hosting());
        input.put("model", modelInput);
        input.put("grants", inputGrants);
        Response response;
        try {
            response = http.post().uri(PATH).body(Map.of("input", input)).retrieve().body(Response.class);
        } catch (RestClientException e) {
            throw new PolicyUnavailableException("OPA did not answer", e);
        }
        Map<String, PolicyVerdict> verdicts = new HashMap<>();
        if (response != null && response.result() != null) {
            response.result().forEach((grantId, v) -> verdicts.put(grantId, v.maxLevel() >= 0
                    ? PolicyVerdict.allow(v.maxLevel()) : PolicyVerdict.deny(reason(v.reason()))));
        }
        return verdicts;
    }

    private static List<String> sorted(Set<String> values) {
        return values.stream().sorted().toList();
    }

    private static DenialReason reason(@Nullable String code) {
        try {
            return code == null || code.isBlank() ? DenialReason.NO_GRANT : DenialReason.valueOf(code);
        } catch (IllegalArgumentException e) {
            return DenialReason.NO_GRANT;
        }
    }
}
