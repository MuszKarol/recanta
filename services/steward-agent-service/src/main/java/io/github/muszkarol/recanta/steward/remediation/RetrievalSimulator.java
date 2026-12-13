package io.github.muszkarol.recanta.steward.remediation;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** {@code POST /internal/retrieval/simulate}: the search the original caller would get now, without its token. */
public class RetrievalSimulator implements RemediationPorts.Simulator {

    record SimulateRequest(String query, @Nullable String userId, String agentId, @Nullable String purpose,
            List<String> versionIds, int topK, String reason) {}

    record Citation(String chunkId) {}

    record Result(String content, Citation citation, int classification) {}

    record Results(List<Result> results) {}

    private final RestClient http;
    private final Function<String, String> registrationForTenant;
    private final int topK;

    public RetrievalSimulator(RestClient http, Function<String, String> registrationForTenant, int topK) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
        this.topK = topK;
    }

    @Override
    public List<RemediationPorts.Chunk> search(String tenantId, RemediationPorts.Stored original,
            List<String> versionIds, String reason) {
        String userId = original.subjectId().equals(original.agentId()) ? null : original.subjectId();
        Results results;
        try {
            results = http.post().uri("/internal/retrieval/simulate")
                    .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                            registrationForTenant.apply(tenantId)))
                    .body(new SimulateRequest(original.question(), userId, original.agentId(), original.purpose(),
                            versionIds, topK, reason))
                    .retrieve().body(Results.class);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == HttpStatus.FORBIDDEN.value()) {
                throw new RemediationPorts.Denied("The original caller may no longer read the replacement");
            }
            throw e;
        }
        if (results == null || results.results() == null) {
            return List.of();
        }
        return results.results().stream()
                .map(r -> new RemediationPorts.Chunk(r.citation().chunkId(), r.content(), r.classification()))
                .toList();
    }
}
