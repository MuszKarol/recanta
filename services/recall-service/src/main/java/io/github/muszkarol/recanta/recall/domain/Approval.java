package io.github.muszkarol.recanta.recall.domain;

import java.time.Instant;

public record Approval(String actorId, ApprovalRole role, Instant approvedAt) {}
