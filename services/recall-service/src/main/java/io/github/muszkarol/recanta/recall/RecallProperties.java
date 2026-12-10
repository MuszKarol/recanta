package io.github.muszkarol.recanta.recall;

import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param readLinkSecret      HMAC key for read-confirmation links, at least 32 characters
 * @param revocationPageSize  revocations per page of the agent feed
 */
@ConfigurationProperties("recanta.recall")
public record RecallProperties(
        @Nullable Map<Severity, Duration> ackDeadlines,
        @Nullable Duration reminderAfter,
        @Nullable String dpoEmail,
        String publicUrl,
        String readLinkSecret,
        String mailFrom,
        int revocationPageSize,
        Lineage lineage,
        Directory directory,
        @Nullable Notifications notifications,
        Temporal temporal) {

    public RecallProperties {
        revocationPageSize = revocationPageSize <= 0 ? 100 : revocationPageSize;
        notifications = notifications == null ? new Notifications(null, null, null, null) : notifications;
    }

    /**
     * @param clientRegistration  OAuth2 client used for tenants without their own entry
     * @param tenantRegistrations per-tenant OAuth2 clients; a client credentials token carries one tenant
     */
    public record Lineage(String url, String clientRegistration, @Nullable Map<String, String> tenantRegistrations) {

        public Lineage {
            tenantRegistrations = tenantRegistrations == null ? Map.of() : Map.copyOf(tenantRegistrations);
        }

        public String registrationFor(String tenantId) {
            return tenantRegistrations.getOrDefault(tenantId, clientRegistration);
        }
    }

    public enum Delivery { DIRECT, SERVICE }

    /**
     * @param delivery DIRECT sends email from this service (MVP); SERVICE hands notifications to
     *                 notification-service, which also answers read links
     */
    public record Notifications(@Nullable Delivery delivery, @Nullable String url,
            @Nullable String clientRegistration, @Nullable Map<String, String> tenantRegistrations) {

        public Notifications {
            delivery = delivery == null ? Delivery.DIRECT : delivery;
            clientRegistration = clientRegistration == null ? "notifications" : clientRegistration;
            tenantRegistrations = tenantRegistrations == null ? Map.of() : Map.copyOf(tenantRegistrations);
        }

        public String registrationFor(String tenantId) {
            return tenantRegistrations.getOrDefault(tenantId, clientRegistration);
        }
    }

    /** @param url Keycloak base URL; without it every person is notified through export */
    public record Directory(@Nullable String url, String realm, String clientRegistration) {

        public boolean enabled() {
            return url != null && !url.isBlank();
        }
    }

    /** @param enabled false runs no worker, for tooling that only needs the web layer */
    public record Temporal(String target, String namespace, String taskQueue, boolean enabled) {}
}
