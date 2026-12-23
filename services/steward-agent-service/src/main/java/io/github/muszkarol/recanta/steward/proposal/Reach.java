package io.github.muszkarol.recanta.steward.proposal;

/**
 * Reach of the old version from lineage.
 *
 * @param cited     parties whose highest exposure is CITED or above
 * @param delivered parties whose highest exposure is DELIVERED or PROPAGATED
 */
public record Reach(String impactId, long cited, long delivered, long external) {}
