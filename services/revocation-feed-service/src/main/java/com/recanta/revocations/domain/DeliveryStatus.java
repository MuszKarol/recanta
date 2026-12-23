package com.recanta.revocations.domain;

/** PENDING waits for its next attempt; the rest are final. ACKED wins over everything once the agent confirms. */
public enum DeliveryStatus {
    PENDING,
    DELIVERED,
    FAILED,
    ACKED
}
