package io.github.muszkarol.recanta.retrieval.application.port.in;

import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import java.time.Instant;
import java.util.Set;

public record GrantRequest(String agentId, Set<String> spaceIds, Set<String> purposes, int maxLevel,
        Anonymization anonymization, Set<String> allowedModels, int maxChunks, Instant expiresAt) {}
