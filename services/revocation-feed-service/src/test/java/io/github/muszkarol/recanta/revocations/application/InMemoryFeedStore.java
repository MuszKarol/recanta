package io.github.muszkarol.recanta.revocations.application;

import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import io.github.muszkarol.recanta.revocations.domain.Endpoint;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

class InMemoryFeedStore implements FeedPorts.EndpointStore, FeedPorts.DeliveryStore, FeedPorts.SecretStore {

    record Secret(String tenantId, String agentId, byte[] sealed, Instant createdAt, @Nullable Instant expiresAt) {}

    final Map<String, Endpoint> endpoints = new LinkedHashMap<>();
    final Map<String, Delivery> deliveries = new LinkedHashMap<>();
    final List<Secret> secrets = new ArrayList<>();

    @Override
    public Optional<Endpoint> find(String tenantId, String agentId) {
        return Optional.ofNullable(endpoints.get(tenantId + "/" + agentId));
    }

    @Override
    public void upsertIfNewer(Endpoint e) {
        endpoints.merge(e.tenantId() + "/" + e.agentId(), e, (old, now) -> now.version() > old.version() ? now : old);
    }

    @Override
    public boolean insertIfAbsent(Delivery d) {
        boolean exists = deliveries.values().stream().anyMatch(x -> x.tenantId().equals(d.tenantId())
                && x.revocationId().equals(d.revocationId()) && x.agentId().equals(d.agentId()));
        if (!exists) {
            deliveries.put(d.deliveryId(), d);
        }
        return !exists;
    }

    @Override
    public List<Delivery> claimDue(Instant now, Duration lease, int limit) {
        return deliveries.values().stream().filter(d -> d.status() == DeliveryStatus.PENDING)
                .filter(d -> !d.nextAttemptAt().isAfter(now)).limit(limit).toList();
    }

    @Override
    public boolean save(Delivery d) {
        Delivery current = deliveries.get(d.deliveryId());
        if (current == null || current.status() != DeliveryStatus.PENDING) {
            return false;
        }
        deliveries.put(d.deliveryId(), d);
        return true;
    }

    @Override
    public boolean markAcked(String tenantId, String revocationId, String agentId, Instant at) {
        for (Delivery d : deliveries.values()) {
            if (d.tenantId().equals(tenantId) && d.revocationId().equals(revocationId) && d.agentId().equals(agentId)
                    && d.status() != DeliveryStatus.ACKED) {
                deliveries.put(d.deliveryId(), new Delivery(d.deliveryId(), tenantId, revocationId, agentId, d.url(),
                        d.payload(), DeliveryStatus.ACKED, d.attempts(), d.nextAttemptAt(), d.lastError(),
                        d.lastStatusCode(), d.createdAt(), at));
                return true;
            }
        }
        return false;
    }

    @Override
    public List<Delivery> recent(String tenantId, String agentId, int limit) {
        return deliveries.values().stream().filter(d -> d.tenantId().equals(tenantId) && d.agentId().equals(agentId))
                .sorted(Comparator.comparing(Delivery::createdAt).reversed()).limit(limit).toList();
    }

    @Override
    public void add(String tenantId, String agentId, byte[] sealed, Instant createdAt) {
        secrets.add(new Secret(tenantId, agentId, sealed, createdAt, null));
    }

    @Override
    public void expireOthers(String tenantId, String agentId, Instant newestCreatedAt, Instant expiresAt) {
        secrets.replaceAll(s -> s.tenantId().equals(tenantId) && s.agentId().equals(agentId)
                && s.createdAt().isBefore(newestCreatedAt) && (s.expiresAt() == null || s.expiresAt().isAfter(expiresAt))
                        ? new Secret(tenantId, agentId, s.sealed(), s.createdAt(), expiresAt) : s);
    }

    @Override
    public List<FeedPorts.StoredSecret> valid(String tenantId, String agentId, Instant now) {
        return secrets.stream().filter(s -> s.tenantId().equals(tenantId) && s.agentId().equals(agentId))
                .filter(s -> s.expiresAt() == null || s.expiresAt().isAfter(now))
                .sorted(Comparator.comparing(Secret::createdAt).reversed())
                .map(s -> new FeedPorts.StoredSecret(s.createdAt(), s.sealed())).toList();
    }

    @Override
    public void reseal(String tenantId, String agentId, Instant createdAt, byte[] sealed) {
        secrets.replaceAll(s -> s.tenantId().equals(tenantId) && s.agentId().equals(agentId)
                && s.createdAt().equals(createdAt) ? new Secret(tenantId, agentId, sealed, createdAt, s.expiresAt()) : s);
    }
}
