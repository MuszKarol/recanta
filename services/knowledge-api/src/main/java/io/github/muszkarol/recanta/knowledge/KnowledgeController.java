package io.github.muszkarol.recanta.knowledge;

import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public agent API of contracts/openapi/knowledge-api.yaml. Only the operations of the contract are exposed;
 * each is relayed to the service that owns it, which validates the body and the caller.
 */
@RestController
@RequestMapping(path = "/api/knowledge", version = "1")
class KnowledgeController {

    private final Relay relay;

    KnowledgeController(Relay relay) {
        this.relay = relay;
    }

    @PostMapping("/search")
    ResponseEntity<byte[]> search(@AuthenticationPrincipal Jwt jwt, @RequestBody byte[] body,
            @RequestHeader(name = Relay.MODEL_HEADER, required = false) @Nullable String model) {
        return relay.forward(Backend.RETRIEVAL, HttpMethod.POST, "search", jwt.getTokenValue(), model, Map.of(),
                body, "/api/knowledge/search");
    }

    @GetMapping("/documents/{documentId}")
    ResponseEntity<byte[]> document(@AuthenticationPrincipal Jwt jwt, @PathVariable String documentId,
            @RequestParam(required = false) @Nullable String version,
            @RequestHeader(name = Relay.MODEL_HEADER, required = false) @Nullable String model) {
        Map<String, @Nullable String> query = new HashMap<>();
        query.put("version", version);
        return relay.forward(Backend.RETRIEVAL, HttpMethod.GET, "get_document", jwt.getTokenValue(), model, query,
                null, "/api/knowledge/documents/{id}", documentId);
    }

    @GetMapping("/spaces")
    ResponseEntity<byte[]> spaces(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = Relay.MODEL_HEADER, required = false) @Nullable String model) {
        return relay.forward(Backend.RETRIEVAL, HttpMethod.GET, "list_spaces", jwt.getTokenValue(), model, Map.of(),
                null, "/api/knowledge/spaces");
    }

    @PostMapping("/answers")
    ResponseEntity<byte[]> reportAnswer(@AuthenticationPrincipal Jwt jwt, @RequestBody byte[] body) {
        return relay.forward(Backend.LEDGER, HttpMethod.POST, "report_answer", jwt.getTokenValue(), null, Map.of(),
                body, "/api/knowledge/answers");
    }

    @PostMapping("/answers/{answerId}/deliveries")
    ResponseEntity<byte[]> addDelivery(@AuthenticationPrincipal Jwt jwt, @PathVariable String answerId,
            @RequestBody byte[] body) {
        return relay.forward(Backend.LEDGER, HttpMethod.POST, "add_delivery", jwt.getTokenValue(), null, Map.of(),
                body, "/api/knowledge/answers/{id}/deliveries", answerId);
    }

    @GetMapping("/revocations")
    ResponseEntity<byte[]> revocations(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @Nullable String since) {
        Map<String, @Nullable String> query = new HashMap<>();
        query.put("since", since);
        return relay.forward(Backend.RECALL, HttpMethod.GET, "revocations", jwt.getTokenValue(), null, query, null,
                "/api/knowledge/revocations");
    }

    @PostMapping("/revocations/{revocationId}/ack")
    ResponseEntity<byte[]> ack(@AuthenticationPrincipal Jwt jwt, @PathVariable String revocationId,
            @RequestBody byte[] body) {
        return relay.forward(Backend.RECALL, HttpMethod.POST, "ack_revocation", jwt.getTokenValue(), null,
                Map.of(), body, "/api/knowledge/revocations/{id}/ack", revocationId);
    }
}
