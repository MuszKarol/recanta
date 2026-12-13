package io.github.muszkarol.recanta.retrieval.adapter.out.access;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.AccessScope.SpaceGrant;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.ModelHosting;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** {@code POST /internal/access/decide} with the message shapes of {@code access_decision.proto}. */
public class AccessDecisionClient implements AccessDecisionPort {

    private final RestClient http;

    public AccessDecisionClient(RestClient http) {
        this.http = http;
    }

    record Caller(String tenantId, String subjectId, @Nullable String actorId, @Nullable String clientId,
            @Nullable String purpose) {}

    record Model(@Nullable String name, String hosting) {}

    record Request(Caller caller, Model model, List<String> requestedSpaceIds) {}

    record Space(String spaceId, int maxLevel, String grantId, String anonymization, int maxChunks) {}

    record Response(boolean allowed, @Nullable String denialReason, @Nullable List<Space> spaces) {}

    @Override
    public RemoteDecision decide(CallerContext caller, ModelUse model, Collection<String> requestedSpaces) {
        Request request = new Request(new Caller(caller.tenantId(), caller.subjectId(), caller.actorId(),
                caller.clientId(), caller.purpose()), new Model(model.modelId(),
                model.hosting() == ModelHosting.LOCAL ? "local" : "external"), List.copyOf(requestedSpaces));
        Response response;
        try {
            response = http.post().uri("/internal/access/decide").body(request).retrieve().body(Response.class);
        } catch (RestClientException e) {
            throw new DecisionUnavailableException("access-decision-service did not answer", e);
        }
        if (response == null) {
            throw new DecisionUnavailableException("Empty answer from access-decision-service", null);
        }
        Map<String, SpaceGrant> spaces = new HashMap<>();
        if (response.allowed() && response.spaces() != null) {
            for (Space s : response.spaces()) {
                spaces.put(s.spaceId(), new SpaceGrant(s.maxLevel(), s.grantId(),
                        anonymization(s.anonymization()), s.maxChunks()));
            }
        }
        return new RemoteDecision(spaces, response.denialReason());
    }

    /** Anything this service does not know is redacted the strictest way. */
    private static Anonymization anonymization(@Nullable String value) {
        if (value != null) {
            for (Anonymization a : Anonymization.values()) {
                if (a.name().equals(value)) {
                    return a;
                }
            }
        }
        return Anonymization.MASKED;
    }
}
