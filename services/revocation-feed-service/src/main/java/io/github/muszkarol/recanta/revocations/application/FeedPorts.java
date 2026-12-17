package io.github.muszkarol.recanta.revocations.application;

import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.Endpoint;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Outbound ports of the feed. */
public final class FeedPorts {

    private FeedPorts() {}

    public interface EndpointStore {

        Optional<Endpoint> find(String tenantId, String agentId);

        /** Stores the endpoint unless a newer version is already known. */
        void upsertIfNewer(Endpoint endpoint);
    }

    public interface DeliveryStore {

        /** Returns false when this revocation was already queued for the agent. */
        boolean insertIfAbsent(Delivery delivery);

        /** Leases due PENDING deliveries so concurrent dispatchers never send the same one. */
        List<Delivery> claimDue(Instant now, Duration lease, int limit);

        /** Records an attempt unless the delivery left PENDING meanwhile, for example by an ACK. */
        boolean save(Delivery delivery);

        /** Marks the agent's delivery ACKED; returns false when there was none. */
        boolean markAcked(String tenantId, String revocationId, String agentId, Instant at);

        List<Delivery> recent(String tenantId, String agentId, int limit);
    }

    public interface SecretStore {

        void add(String tenantId, String agentId, byte[] sealed, Instant createdAt);

        /** Lets every other unexpired secret of the agent run out at {@code expiresAt}. */
        void expireOthers(String tenantId, String agentId, Instant newestCreatedAt, Instant expiresAt);

        List<StoredSecret> valid(String tenantId, String agentId, Instant now);

        /** Replaces the sealed value of one secret, keeping its validity. */
        void reseal(String tenantId, String agentId, Instant createdAt, byte[] sealed);
    }

    public record StoredSecret(Instant createdAt, byte[] sealed) {}

    public interface WebhookTransport {

        record Response(@Nullable Integer status, @Nullable String error) {

            public boolean ok() {
                return status != null && status >= 200 && status < 300;
            }
        }

        Response post(URI url, Map<String, String> headers, String body);
    }
}
