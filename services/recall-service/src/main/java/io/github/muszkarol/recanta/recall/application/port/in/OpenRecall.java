package io.github.muszkarol.recanta.recall.application.port.in;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** @param awarenessAt when the problem was identified; now when absent */
public record OpenRecall(RecallType type, Severity severity, String reason, RecallScope scope,
        @Nullable String replacementVersionId, @Nullable Instant awarenessAt) {}
