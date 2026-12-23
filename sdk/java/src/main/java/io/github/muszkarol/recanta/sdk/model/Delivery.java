package io.github.muszkarol.recanta.sdk.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Where an answer went after the chat, such as a ticket or an email.
 *
 * @param target      address of the artifact, for example a ticket URL
 * @param deliveredAt the time of the report when null
 */
public record Delivery(DeliveryChannel channel, String target, String recipientId, @Nullable Instant deliveredAt) {}
