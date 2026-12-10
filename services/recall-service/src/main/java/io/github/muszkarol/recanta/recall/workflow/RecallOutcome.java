package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.recall.domain.RecallStatus;

public record RecallOutcome(String recallId, RecallStatus status, int revocationsIssued, int notificationsSent) {}
