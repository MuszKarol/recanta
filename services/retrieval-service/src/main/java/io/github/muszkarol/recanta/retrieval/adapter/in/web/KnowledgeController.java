package io.github.muszkarol.recanta.retrieval.adapter.in.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.model.Channel;
import io.github.muszkarol.recanta.retrieval.application.RetrievalService;
import io.github.muszkarol.recanta.retrieval.application.port.in.DocumentView;
import io.github.muszkarol.recanta.retrieval.application.port.in.RequestOrigin;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchQuery;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.SpaceView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;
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
 * Agent-facing API. mcp-server relays the caller's token and sets the channel and tool headers; identity is
 * always taken from the token validated here.
 */
@RestController
@RequestMapping("/api/knowledge")
class KnowledgeController {

    static final String MODEL_HEADER = "Recanta-Model";
    static final String CHANNEL_HEADER = "Recanta-Channel";
    static final String TOOL_HEADER = "Recanta-Tool";
    static final String MODEL_CLAIM = "model";

    private final RetrievalService retrieval;

    KnowledgeController(RetrievalService retrieval) {
        this.retrieval = retrieval;
    }

    /** PostgreSQL text cannot hold NUL, so such a query is refused before it reaches the database. */
    static final String NO_NUL = "[^\\x00]*";

    record SearchRequest(@NotBlank @Size(max = 4000) @Pattern(regexp = NO_NUL) String query,
            @Nullable List<String> spaces, @Nullable @Min(1) @Max(50) Integer topK) {}

    @PostMapping("/search")
    SearchResult search(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SearchRequest r,
            @RequestHeader(name = MODEL_HEADER, required = false) @Nullable String model,
            @RequestHeader(name = CHANNEL_HEADER, required = false) @Nullable String channel,
            @RequestHeader(name = TOOL_HEADER, required = false) @Nullable String tool) {
        RequestOrigin origin = origin(channel, tool, "search", model(jwt, model));
        return retrieval.search(CallerContext.from(jwt), new SearchQuery(r.query(),
                r.spaces() == null ? List.of() : r.spaces(), r.topK() == null ? 8 : r.topK(), origin.modelId(),
                origin.channel(), origin.toolName()));
    }

    @GetMapping("/documents/{documentId}")
    DocumentView document(@AuthenticationPrincipal Jwt jwt, @PathVariable String documentId,
            @RequestParam(required = false) @Nullable String version,
            @RequestHeader(name = MODEL_HEADER, required = false) @Nullable String model,
            @RequestHeader(name = CHANNEL_HEADER, required = false) @Nullable String channel,
            @RequestHeader(name = TOOL_HEADER, required = false) @Nullable String tool) {
        return retrieval.document(CallerContext.from(jwt), documentId, version,
                origin(channel, tool, "get_document", model(jwt, model)));
    }

    @GetMapping("/spaces")
    List<SpaceView> spaces(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = MODEL_HEADER, required = false) @Nullable String model) {
        return retrieval.spaces(CallerContext.from(jwt), model(jwt, model));
    }

    /** The token's model claim wins: the header is set by the agent itself and is only a fallback. */
    private static @Nullable String model(Jwt jwt, @Nullable String header) {
        String claim = jwt.getClaimAsString(MODEL_CLAIM);
        return claim != null && !claim.isBlank() ? claim : header;
    }

    private static RequestOrigin origin(@Nullable String channel, @Nullable String tool, String defaultTool,
            @Nullable String model) {
        Channel c = "MCP".equalsIgnoreCase(channel) ? Channel.MCP : Channel.REST;
        String name = tool == null || !tool.matches("[a-z_]{1,40}") ? defaultTool : tool;
        return new RequestOrigin(c, name, model);
    }
}
