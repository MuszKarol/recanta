package io.github.muszkarol.recanta.mcp;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param resourceUrl public URL of the MCP endpoint, announced in the protected resource metadata (RFC 9728)
 * @param issuer      authorization server clients obtain tokens from
 */
@ConfigurationProperties("recanta.mcp")
public record RecantaMcpProperties(
        String retrievalUrl,
        String ledgerUrl,
        String recallUrl,
        String resourceUrl,
        String issuer,
        @Nullable List<String> scopes) {

    public RecantaMcpProperties {
        scopes = scopes == null ? List.of("knowledge:search", "knowledge:read", "knowledge:report") : List.copyOf(scopes);
    }
}
