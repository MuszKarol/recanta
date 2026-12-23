package io.github.muszkarol.recanta.mcp;

import io.github.muszkarol.recanta.mcp.KnowledgeTypes.AnswerReceipt;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.AnswerReport;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.DocumentView;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.RevocationPage;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.SearchRequest;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.SearchResponse;
import io.github.muszkarol.recanta.mcp.KnowledgeTypes.SpaceView;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Token relay to the services behind the agent API: identity is re-validated downstream on every call. */
public class KnowledgeClient {

    static final String CHANNEL = "MCP";

    private final RestClient retrieval;
    private final RestClient ledger;
    private final RestClient recall;

    public KnowledgeClient(RestClient retrieval, RestClient ledger, RestClient recall) {
        this.retrieval = retrieval;
        this.ledger = ledger;
        this.recall = recall;
    }

    public SearchResponse search(String token, @Nullable String model, SearchRequest request) {
        return call(() -> retrieval.post().uri("/api/knowledge/search")
                .headers(h -> relay(h, token, model, "search_knowledge")).body(request)
                .retrieve().body(SearchResponse.class));
    }

    public DocumentView document(String token, @Nullable String model, String documentId, @Nullable String version) {
        return call(() -> retrieval.get()
                .uri(u -> u.path("/api/knowledge/documents/{id}").queryParamIfPresent("version",
                        java.util.Optional.ofNullable(version)).build(documentId))
                .headers(h -> relay(h, token, model, "get_document"))
                .retrieve().body(DocumentView.class));
    }

    public List<SpaceView> spaces(String token, @Nullable String model) {
        return call(() -> retrieval.get().uri("/api/knowledge/spaces")
                .headers(h -> relay(h, token, model, "list_spaces"))
                .retrieve().body(new ParameterizedTypeReference<List<SpaceView>>() {}));
    }

    public AnswerReceipt report(String token, AnswerReport report) {
        return call(() -> ledger.post().uri("/api/knowledge/answers")
                .headers(h -> relay(h, token, null, "report_answer")).body(report)
                .retrieve().body(AnswerReceipt.class));
    }

    public void ack(String token, String revocationId, int removedCount) {
        call(() -> recall.post().uri("/api/knowledge/revocations/{id}/ack", revocationId)
                .headers(h -> relay(h, token, null, "ack_revocation")).body(Map.of("removedCount", removedCount))
                .retrieve().toBodilessEntity());
    }

    public RevocationPage revocations(String token, @Nullable String since) {
        return call(() -> recall.get()
                .uri(u -> u.path("/api/knowledge/revocations").queryParamIfPresent("since",
                        java.util.Optional.ofNullable(since)).build())
                .headers(h -> relay(h, token, null, "revocations"))
                .retrieve().body(RevocationPage.class));
    }

    private static void relay(HttpHeaders headers, String token, @Nullable String model, String tool) {
        headers.setBearerAuth(token);
        headers.set("Recanta-Channel", CHANNEL);
        headers.set("Recanta-Tool", tool);
        if (model != null) {
            headers.set("Recanta-Model", model);
        }
    }

    private static <T> T call(Supplier<@Nullable T> request) {
        try {
            T result = request.get();
            if (result == null) {
                throw new ToolFailure("EMPTY_RESPONSE", "Downstream returned no body");
            }
            return result;
        } catch (RestClientResponseException e) {
            String body = e.getResponseBodyAsString();
            String reason = extract(body, "reason");
            if (reason == null) {
                reason = extract(body, "code");
            }
            throw new ToolFailure(reason == null ? "HTTP_" + e.getStatusCode().value() : reason,
                    "request refused with status " + e.getStatusCode().value(), e);
        }
    }

    private static @Nullable String extract(String json, String field) {
        var m = java.util.regex.Pattern.compile("\"" + field + "\"\\s*:\\s*\"([A-Z_]+)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }
}
