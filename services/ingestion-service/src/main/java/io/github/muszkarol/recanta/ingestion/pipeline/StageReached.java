package io.github.muszkarol.recanta.ingestion.pipeline;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** @param detail a short outcome of the step, for example the number of chunks or the failure reason */
public record StageReached(Stage stage, Instant at, @Nullable String detail) {}
