package io.github.muszkarol.recanta.notifications;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param readLinkSecret HMAC key for read-confirmation links, at least 32 characters
 * @param channels       default channel order; a person's preference comes first when it is on this list
 * @param tenantChannels channel order per tenant, replacing the default
 */
@ConfigurationProperties("recanta.notifications")
public record NotificationProperties(
        String publicUrl,
        String readLinkSecret,
        String mailFrom,
        @Nullable List<NotificationChannel> channels,
        @Nullable Map<String, List<NotificationChannel>> tenantChannels,
        @Nullable Slack slack,
        @Nullable Teams teams,
        Directory directory,
        @Nullable Duration retryInitial,
        @Nullable Duration retryMax,
        @Nullable Integer maxAttempts,
        @Nullable Duration timeout,
        @Nullable Duration lease,
        @Nullable Integer batchSize) {

    public NotificationProperties {
        channels = channels == null || channels.isEmpty() ? List.of(NotificationChannel.EMAIL) : List.copyOf(channels);
        tenantChannels = tenantChannels == null ? Map.of() : Map.copyOf(tenantChannels);
        slack = slack == null ? new Slack(null, null) : slack;
        teams = teams == null ? new Teams(null) : teams;
        retryInitial = retryInitial == null ? Duration.ofMinutes(1) : retryInitial;
        retryMax = retryMax == null ? Duration.ofHours(1) : retryMax;
        maxAttempts = maxAttempts == null ? 8 : maxAttempts;
        timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
        lease = lease == null ? Duration.ofMinutes(2) : lease;
        batchSize = batchSize == null ? 50 : batchSize;
    }

    public List<NotificationChannel> channelsFor(String tenantId) {
        return tenantChannels.getOrDefault(tenantId, channels);
    }

    /** @param botToken Slack bot token with {@code chat:write} and {@code users:read.email}; empty disables Slack */
    public record Slack(@Nullable String botToken, @Nullable URI url) {

        public Slack {
            url = url == null ? URI.create("https://slack.com/api") : url;
        }

        public boolean enabled() {
            return botToken != null && !botToken.isBlank();
        }
    }

    /** @param webhooks Teams workflow URL per tenant; the URL carries its own signature, so it is a secret */
    public record Teams(@Nullable Map<String, URI> webhooks) {

        public Teams {
            webhooks = webhooks == null ? Map.of() : Map.copyOf(webhooks);
        }

        public boolean enabled() {
            return !webhooks.isEmpty();
        }
    }

    /** @param url Keycloak base URL; without it nobody can be reached */
    public record Directory(@Nullable String url, String realm, String clientRegistration) {

        public boolean enabled() {
            return url != null && !url.isBlank();
        }
    }
}
