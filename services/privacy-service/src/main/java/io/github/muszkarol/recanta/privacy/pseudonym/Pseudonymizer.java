package io.github.muszkarol.recanta.privacy.pseudonym;

/** Deterministic keyed token per tenant: the same value always maps to the same pseudonym within a tenant. */
public interface Pseudonymizer {

    String token(String tenantId, String normalizedValue);
}
