package io.github.muszkarol.recanta.mcp;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpTransportContextExtractor;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.function.ServerRequest;

/**
 * Puts the token that Spring Security already validated into the MCP transport context, so tools can relay it
 * whatever thread runs them. The raw Authorization header is never trusted on its own.
 */
public final class CallerToken implements McpTransportContextExtractor<ServerRequest> {

    static final String TOKEN = "recanta.token";
    static final String MODEL = "recanta.model";

    @Override
    public McpTransportContext extract(ServerRequest request) {
        if (request.principal().orElse(null) instanceof JwtAuthenticationToken auth) {
            String model = auth.getToken().getClaimAsString("model");
            return McpTransportContext.create(model == null
                    ? Map.of(TOKEN, auth.getToken().getTokenValue())
                    : Map.of(TOKEN, auth.getToken().getTokenValue(), MODEL, model));
        }
        return McpTransportContext.EMPTY;
    }

    public static String token(McpTransportContext context) {
        Object token = context.get(TOKEN);
        if (token == null) {
            throw new ToolFailure("UNAUTHENTICATED", "No validated caller token");
        }
        return token.toString();
    }

    public static @Nullable String model(McpTransportContext context) {
        Object model = context.get(MODEL);
        return model == null ? null : model.toString();
    }
}
