package io.github.muszkarol.recanta.sdk.model;

/** A verified webhook; {@code deliveryId} stays the same across retries, so it can deduplicate. */
public record WebhookEvent(String event, String deliveryId, Revocation revocation) {}
