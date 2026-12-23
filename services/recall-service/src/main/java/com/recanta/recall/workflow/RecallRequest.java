package com.recanta.recall.workflow;

import com.recanta.contracts.model.RecallType;
import com.recanta.contracts.model.Severity;
import java.time.Duration;
import java.time.Instant;

/** @param reminderAfter when unread notifications get their one reminder */
public record RecallRequest(String recallId, RecallType type, Severity severity, Instant awarenessAt,
        Duration reminderAfter) {}
