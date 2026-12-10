package io.github.muszkarol.recanta.commons.authz;

import java.net.URI;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("recanta.openfga")
public record OpenFgaProperties(
        @Nullable URI apiUrl,
        @Nullable String storeId,
        @Nullable String authorizationModelId,
        @Nullable Duration timeout) {

    public Duration timeoutOrDefault() {
        return timeout == null ? Duration.ofSeconds(2) : timeout;
    }
}
