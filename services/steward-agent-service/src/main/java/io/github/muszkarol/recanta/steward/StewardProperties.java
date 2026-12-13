package io.github.muszkarol.recanta.steward;

import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param reachWindow how far back answers citing the old version count towards a proposal
 * @param maxChangesForModel changed sentences sent to the model at most; the rest are judged by the rules only
 */
@ConfigurationProperties("recanta.steward")
public record StewardProperties(
        @Nullable Duration reachWindow,
        int maxChangesForModel,
        Client lineage,
        Client recall,
        Models models) {

    /** Tokens carry one tenant, so each tenant may map to its own client registration. */
    public record Client(String url, String clientRegistration, @Nullable Map<String, String> tenantRegistrations) {

        public Client {
            tenantRegistrations = tenantRegistrations == null ? Map.of() : Map.copyOf(tenantRegistrations);
        }

        public String registrationFor(String tenantId) {
            return tenantRegistrations.getOrDefault(tenantId, clientRegistration);
        }
    }

    /** @param model chat model to ask; model-gateway's default when absent */
    public record Models(String url, String clientRegistration, @Nullable String model) {}

    public StewardProperties {
        reachWindow = reachWindow == null ? Duration.ofDays(90) : reachWindow;
        maxChangesForModel = maxChangesForModel <= 0 ? 20 : maxChangesForModel;
    }
}
