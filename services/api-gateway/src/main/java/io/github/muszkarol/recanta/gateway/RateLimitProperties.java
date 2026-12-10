package io.github.muszkarol.recanta.gateway;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Token bucket per OAuth client.
 *
 * @param replenishPerSecond tokens added each second
 * @param burst              bucket size, the largest burst a client may send
 * @param clients            overrides keyed by client id
 */
@ConfigurationProperties("recanta.gateway.rate-limit")
public record RateLimitProperties(
        @Nullable Integer replenishPerSecond,
        @Nullable Integer burst,
        @Nullable Map<String, Limit> clients) {

    public record Limit(int replenishPerSecond, int burst) {

        public Limit {
            if (replenishPerSecond < 1 || burst < replenishPerSecond) {
                throw new IllegalArgumentException("burst must be at least replenishPerSecond, both positive");
            }
        }
    }

    public RateLimitProperties {
        replenishPerSecond = replenishPerSecond == null ? 20 : replenishPerSecond;
        burst = burst == null ? 2 * replenishPerSecond : burst;
        clients = clients == null ? Map.of() : Map.copyOf(clients);
    }

    public Limit limitFor(String clientId) {
        return clients.getOrDefault(clientId, new Limit(replenishPerSecond, burst));
    }
}
