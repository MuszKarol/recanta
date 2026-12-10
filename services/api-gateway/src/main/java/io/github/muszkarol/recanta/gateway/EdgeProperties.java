package io.github.muszkarol.recanta.gateway;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param resourceUrl public URL of the MCP endpoint behind this gateway (RFC 9728 {@code resource})
 * @param issuer      authorization server clients obtain tokens from
 */
@ConfigurationProperties("recanta.gateway")
public record EdgeProperties(String resourceUrl, String issuer, @Nullable List<String> scopes) {

    public EdgeProperties {
        scopes = scopes == null ? List.of("knowledge:search", "knowledge:read", "knowledge:report") : List.copyOf(scopes);
    }
}
