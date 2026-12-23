package io.github.muszkarol.recanta.sdk.model;

/** A space the agent may search, with the highest classification it may receive. */
public record SpaceAccess(String spaceId, int maxClassification) {}
