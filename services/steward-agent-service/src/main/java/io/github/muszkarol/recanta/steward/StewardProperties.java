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
        Models models,
        @Nullable Remediation remediation,
        @Nullable Screening screening) {

    /** Tokens carry one tenant, so each tenant may map to its own client registration. */
    public record Client(String url, String clientRegistration, @Nullable Map<String, String> tenantRegistrations) {

        public Client {
            tenantRegistrations = tenantRegistrations == null ? Map.of() : Map.copyOf(tenantRegistrations);
        }

        public String registrationFor(String tenantId) {
            return tenantRegistrations.getOrDefault(tenantId, clientRegistration);
        }
    }

    /** @param model chat model to ask; model-gateway's default when absent or blank */
    public record Models(String url, String clientRegistration, @Nullable String model) {

        public Models {
            model = model == null || model.isBlank() ? null : model;
        }
    }

    /**
     * Answer remediation after approved recalls of outdated or wrong knowledge.
     *
     * @param retrievalUrl       retrieval-service, which searches the replacement as the original caller would
     * @param clientRegistration OAuth2 client for recall-service inputs and retrieval simulations
     * @param topK               excerpts of the replacement given to the model per answer
     * @param contentKey         base64 key of at least 32 bytes that encrypts stored texts, unless OpenBao is set
     * @param openbao            OpenBao transit engine for the texts; preferred over a local key
     */
    public record Remediation(boolean enabled, @Nullable String retrievalUrl, @Nullable String clientRegistration,
            @Nullable Map<String, String> tenantRegistrations, int topK, @Nullable Duration pollInterval,
            @Nullable Duration lease, int maxAttempts, @Nullable String contentKey, @Nullable OpenBao openbao) {

        public Remediation {
            clientRegistration = clientRegistration == null ? "remediation" : clientRegistration;
            tenantRegistrations = tenantRegistrations == null ? Map.of() : Map.copyOf(tenantRegistrations);
            topK = topK <= 0 ? 5 : topK;
            pollInterval = pollInterval == null ? Duration.ofSeconds(15) : pollInterval;
            lease = lease == null ? Duration.ofMinutes(10) : lease;
            maxAttempts = maxAttempts <= 0 ? 8 : maxAttempts;
        }

        public String registrationFor(String tenantId) {
            return tenantRegistrations.getOrDefault(tenantId, clientRegistration);
        }
    }

    /** Second PII pass and metadata suggestions; catalog-service must wait for them when this is on. */
    public record Screening(boolean enabled, int windowChars, int maxWindows, int metadataChars, int maxSpans) {}

    public record OpenBao(@Nullable String url, @Nullable String token, @Nullable String keyPrefix) {

        public boolean enabled() {
            return url != null && !url.isBlank();
        }
    }

    public StewardProperties {
        reachWindow = reachWindow == null ? Duration.ofDays(90) : reachWindow;
        maxChangesForModel = maxChangesForModel <= 0 ? 20 : maxChangesForModel;
        remediation = remediation == null
                ? new Remediation(false, null, null, null, 0, null, null, 0, null, null) : remediation;
        screening = screening == null ? new Screening(false, 0, 0, 0, 0) : screening;
    }
}
