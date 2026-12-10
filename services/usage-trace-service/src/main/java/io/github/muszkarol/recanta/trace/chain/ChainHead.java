package io.github.muszkarol.recanta.trace.chain;

import java.time.Instant;

public record ChainHead(String tenantId, long lastSeq, String lastHash, Instant updatedAt) {}
