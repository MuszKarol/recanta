package io.github.muszkarol.recanta.contracts.model;

import org.jspecify.annotations.Nullable;

/**
 * One way to qualify as a reviewer: an OpenFGA relation on every space of the item, a token scope, or both.
 *
 * @param name the owner's name for the role, such as STEWARD or DPO
 */
public record ReviewerRole(String name, @Nullable String relation, @Nullable String scope) {}
