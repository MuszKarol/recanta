package io.github.muszkarol.recanta.revocations.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.RevocationDeliveryFailed;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import io.github.muszkarol.recanta.revocations.domain.RetryPolicy;
import io.github.muszkarol.recanta.revocations.domain.SecretCipher;
import io.github.muszkarol.recanta.revocations.domain.WebhookSignature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.support.TransactionOperations;

/** Sends due webhooks, outside any transaction, and records each outcome in its own transaction. */
public class WebhookDispatcher {

    private final FeedPorts.DeliveryStore deliveries;
    private final FeedPorts.SecretStore secrets;
    private final SecretCipher cipher;
    private final FeedPorts.WebhookTransport transport;
    private final RetryPolicy retry;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final TransactionOperations tx;
    private final Clock clock;
    private final Duration lease;
    private final int batchSize;

    public WebhookDispatcher(FeedPorts.DeliveryStore deliveries, FeedPorts.SecretStore secrets, SecretCipher cipher,
            FeedPorts.WebhookTransport transport, RetryPolicy retry, DomainEventPublisher events, AuditClient audit,
            TransactionOperations tx, Clock clock, Duration lease, int batchSize) {
        this.deliveries = deliveries;
        this.secrets = secrets;
        this.cipher = cipher;
        this.transport = transport;
        this.retry = retry;
        this.events = events;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
        this.lease = lease;
        this.batchSize = batchSize;
    }

    public int batchSize() {
        return batchSize;
    }

    /** Returns how many deliveries were attempted. */
    public int dispatchDue() {
        List<Delivery> due = deliveries.claimDue(clock.instant(), lease, batchSize);
        due.forEach(this::attempt);
        return due.size();
    }

    private void attempt(Delivery delivery) {
        Instant now = clock.instant();
        List<byte[]> keys = secrets.valid(delivery.tenantId(), delivery.agentId(), now).stream()
                .map(sealed -> cipher.decrypt(sealed, aad(delivery.tenantId(), delivery.agentId()))).toList();
        Delivery next;
        if (keys.isEmpty()) {
            next = delivery.attemptFailed(null, "No signing secret for agent " + delivery.agentId(), retry, now);
        } else {
            var response = transport.post(delivery.url(), Map.of(
                    WebhookSignature.HEADER, WebhookSignature.header(keys, now, delivery.payload()),
                    "Recanta-Delivery", delivery.deliveryId(),
                    "Recanta-Event", FeedProjector.EVENT,
                    "Recanta-Attempt", String.valueOf(delivery.attempts() + 1)), delivery.payload());
            next = response.ok() ? delivery.succeeded(response.status(), now)
                    : delivery.attemptFailed(response.status(), response.error() == null
                            ? "HTTP " + response.status() : response.error(), retry, now);
        }
        tx.executeWithoutResult(status -> record(next));
    }

    private void record(Delivery d) {
        if (!deliveries.save(d) || d.status() != DeliveryStatus.FAILED) {
            return;
        }
        Instant at = d.completedAt() == null ? clock.instant() : d.completedAt();
        String error = d.lastError() == null ? "unknown" : d.lastError();
        events.publish(Topics.REVOCATION_DELIVERY_FAILED, EventEnvelope.of("RevocationDeliveryFailed",
                d.tenantId(), null, new RevocationDeliveryFailed(d.tenantId(), d.revocationId(), d.agentId(),
                        d.attempts(), error, at), at));
        audit.record(new AuditEvent(at, d.tenantId(), "SYSTEM", "revocation-feed-service",
                "revocation.webhook_failed", "revocation", d.revocationId(), "FAILED", null,
                Map.of("agentId", d.agentId(), "attempts", String.valueOf(d.attempts()), "error", error)));
    }

    static byte[] aad(String tenantId, String agentId) {
        return (tenantId + "/" + agentId).getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
