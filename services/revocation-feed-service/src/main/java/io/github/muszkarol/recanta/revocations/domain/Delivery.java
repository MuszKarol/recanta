package io.github.muszkarol.recanta.revocations.domain;

import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import java.net.URI;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * One revocation pushed to one agent's webhook.
 *
 * @param payload JSON body, fixed when the revocation arrives so every attempt sends the same bytes
 */
public record Delivery(
        String deliveryId,
        String tenantId,
        String revocationId,
        String agentId,
        URI url,
        String payload,
        DeliveryStatus status,
        int attempts,
        Instant nextAttemptAt,
        @Nullable String lastError,
        @Nullable Integer lastStatusCode,
        Instant createdAt,
        @Nullable Instant completedAt) {

    public Delivery succeeded(int statusCode, Instant now) {
        return new Delivery(deliveryId, tenantId, revocationId, agentId, url, payload, DeliveryStatus.DELIVERED,
                attempts + 1, nextAttemptAt, null, statusCode, createdAt, now);
    }

    /** Schedules the next attempt, or fails the delivery when the policy is exhausted. */
    public Delivery attemptFailed(@Nullable Integer statusCode, String error, RetryPolicy retry, Instant now) {
        int made = attempts + 1;
        boolean last = made >= retry.maxAttempts();
        return new Delivery(deliveryId, tenantId, revocationId, agentId, url, payload,
                last ? DeliveryStatus.FAILED : DeliveryStatus.PENDING, made,
                last ? nextAttemptAt : now.plus(retry.delayAfter(made)), truncate(error), statusCode, createdAt,
                last ? now : null);
    }

    private static String truncate(String error) {
        return error.length() <= 500 ? error : error.substring(0, 500);
    }
}
