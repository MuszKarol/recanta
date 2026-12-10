package io.github.muszkarol.recanta.catalog.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record ReviewDecision(String reviewerId, boolean approved, @Nullable String comment, Instant decidedAt) {}
