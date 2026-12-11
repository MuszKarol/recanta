package io.github.muszkarol.recanta.grants;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param requireRegisteredAgent refuse grants for agents agent-registry-service has not published
 * @param expiryInterval         how often grants past their expiry are ended
 */
@ConfigurationProperties("recanta.grants")
public record GrantProperties(@Nullable Boolean requireRegisteredAgent, @Nullable Duration expiryInterval,
        int expiryBatch) {

    public GrantProperties {
        requireRegisteredAgent = requireRegisteredAgent == null || requireRegisteredAgent;
        expiryInterval = expiryInterval == null ? Duration.ofMinutes(1) : expiryInterval;
        expiryBatch = expiryBatch <= 0 ? 100 : expiryBatch;
    }
}
