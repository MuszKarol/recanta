package io.github.muszkarol.recanta.revocations.application;

import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import io.github.muszkarol.recanta.revocations.domain.Endpoint;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Keeps agent endpoints current and queues a webhook for every revocation an agent with a webhook receives. */
@Transactional
public class FeedProjector {

    public static final String EVENT = "revocation.issued";

    private final FeedPorts.EndpointStore endpoints;
    private final FeedPorts.DeliveryStore deliveries;
    private final JsonMapper json;
    private final Clock clock;

    public FeedProjector(FeedPorts.EndpointStore endpoints, FeedPorts.DeliveryStore deliveries, JsonMapper json,
            Clock clock) {
        this.endpoints = endpoints;
        this.deliveries = deliveries;
        this.json = json;
        this.clock = clock;
    }

    public void on(AgentChanged e) {
        endpoints.upsertIfNewer(new Endpoint(e.tenantId(), e.agentId(),
                e.webhookUrl() == null ? null : URI.create(e.webhookUrl()), "ACTIVE".equals(e.status()),
                e.version()));
    }

    /** Agents without a webhook still read the pull feed; nothing is queued for them. */
    public boolean on(RevocationIssued r) {
        var endpoint = endpoints.find(r.tenantId(), r.agentId()).filter(Endpoint::receivesWebhooks);
        if (endpoint.isEmpty()) {
            return false;
        }
        Instant now = clock.instant();
        String deliveryId = Ids.newId("whd", now);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event", EVENT);
        body.put("deliveryId", deliveryId);
        body.put("revocation", r);
        return deliveries.insertIfAbsent(new Delivery(deliveryId, r.tenantId(), r.revocationId(), r.agentId(),
                endpoint.get().url(), json.writeValueAsString(body), DeliveryStatus.PENDING, 0, now, null, null,
                now, null));
    }

    public void on(RevocationAcked a) {
        deliveries.markAcked(a.tenantId(), a.revocationId(), a.agentId(), a.ackedAt());
    }
}
