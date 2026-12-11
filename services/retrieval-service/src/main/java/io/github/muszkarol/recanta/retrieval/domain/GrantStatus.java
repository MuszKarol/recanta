package io.github.muszkarol.recanta.retrieval.domain;

/** EXPIRED is set by grant-service; the MVP module relies on the expiry date alone. */
public enum GrantStatus { PENDING, ACTIVE, SUSPENDED, REVOKED, EXPIRED }
