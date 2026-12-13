package io.github.muszkarol.recanta.steward.classify;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.steward.diff.Change;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Asks the local chat model through model-gateway, the only path to models. */
public class GatewayModelJudge implements ModelJudge {

    record Message(String role, String content) {}

    record ChatRequest(@Nullable String model, Classification classification, List<Message> messages,
            double temperature) {}

    record ChatReply(String model, String content) {}

    static final String SYSTEM = """
            You compare two versions of a company document. For each pair of sentences, BEFORE is the old wording \
            and AFTER the new one; one side may be empty. Decide whether the changes, taken together, alter what a \
            reader must do, may do, or should believe. Rewording, reordering and style are not material. \
            Answer with JSON only: {"material": true|false, "justification": "<one sentence>"}""";

    private final RestClient http;
    private final @Nullable String model;
    private final JsonMapper json;

    public GatewayModelJudge(RestClient http, @Nullable String model, JsonMapper json) {
        this.http = http;
        this.model = model;
        this.json = json;
    }

    @Override
    public Judgement judge(String tenantId, Classification classification, List<Change> changes) {
        StringBuilder prompt = new StringBuilder();
        for (Change c : changes) {
            prompt.append("BEFORE: ").append(c.before() == null ? "" : c.before()).append('\n')
                    .append("AFTER: ").append(c.after() == null ? "" : c.after()).append("\n\n");
        }
        ChatReply reply;
        try {
            reply = http.post().uri("/api/models/chat")
                    .body(new ChatRequest(model, classification,
                            List.of(new Message("system", SYSTEM), new Message("user", prompt.toString())), 0.0))
                    .retrieve().body(ChatReply.class);
        } catch (RestClientException e) {
            throw new ModelUnavailableException("model-gateway did not answer: " + e.getMessage(), e);
        }
        if (reply == null) {
            throw new ModelUnavailableException("model-gateway returned no reply", null);
        }
        return parse(reply.content());
    }

    Judgement parse(String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new ModelUnavailableException("Model answer is not JSON", null);
        }
        try {
            JsonNode node = json.readTree(content.substring(start, end + 1));
            if (!node.path("material").isBoolean()) {
                throw new ModelUnavailableException("Model answer has no verdict", null);
            }
            String why = node.path("justification").asString("").strip();
            return new Judgement(node.path("material").asBoolean(),
                    why.isEmpty() ? "No justification given" : why.substring(0, Math.min(500, why.length())));
        } catch (JacksonException e) {
            throw new ModelUnavailableException("Model answer is not JSON", e);
        }
    }
}
