package io.github.muszkarol.recanta.contracts.model;

import java.time.Instant;

/** Where an answer ended up; {@code target} is an artifact address such as a ticket URL or mailto link. */
public record Delivery(DeliveryChannel channel, String target, String recipientId, Instant deliveredAt) {}
