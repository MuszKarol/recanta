package com.recanta.recall.workflow;

import com.recanta.recall.domain.RecallStatus;

public record RecallOutcome(String recallId, RecallStatus status, int revocationsIssued, int notificationsSent) {}
