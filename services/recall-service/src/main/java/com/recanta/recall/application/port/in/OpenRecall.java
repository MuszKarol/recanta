package com.recanta.recall.application.port.in;

import com.recanta.contracts.model.RecallType;
import com.recanta.contracts.model.Severity;
import com.recanta.recall.domain.RecallScope;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** @param awarenessAt when the problem was identified; now when absent */
public record OpenRecall(RecallType type, Severity severity, String reason, RecallScope scope,
        @Nullable String replacementVersionId, @Nullable Instant awarenessAt) {}
