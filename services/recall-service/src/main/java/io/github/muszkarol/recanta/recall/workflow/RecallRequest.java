package io.github.muszkarol.recanta.recall.workflow;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Duration;
import java.time.Instant;

/** @param reminderAfter when unread notifications get their one reminder */
public record RecallRequest(String recallId, RecallType type, Severity severity, Instant awarenessAt,
        Duration reminderAfter) {}
