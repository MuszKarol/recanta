package io.github.muszkarol.recanta.audit.log;

import java.time.Instant;

public record ChainHead(String tenantId, long lastSeq, String lastHash, Instant updatedAt) {}
