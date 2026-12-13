package io.github.muszkarol.recanta.gateway;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param resourceUrl    public URL of the MCP endpoint behind this gateway (RFC 9728 {@code resource})
 * @param issuer         authorization server clients obtain tokens from
 * @param allowedOrigins browser origins allowed to call the API, such as the console
 */
@ConfigurationProperties("recanta.gateway")
public record EdgeProperties(String resourceUrl, String issuer, @Nullable List<String> scopes,
        @Nullable List<String> allowedOrigins) {

    public EdgeProperties {
        scopes = scopes == null ? List.of("knowledge:search", "knowledge:read", "knowledge:report") : List.copyOf(scopes);
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }
}
