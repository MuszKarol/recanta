package io.github.muszkarol.recanta.access.domain;

/** What one space allows, from the grant that allows the most there. */
public record SpaceDecision(String spaceId, int maxLevel, String grantId, String anonymization, int maxChunks) {}
