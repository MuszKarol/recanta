package io.github.muszkarol.recanta.lineage.graph;

import java.time.Instant;

/** A chunk returned to an agent in one retrieval, on behalf of a user. */
public record UsageEdge(String requestId, String chunkId, String agentId, String subjectId, Instant occurredAt) {}
