package io.github.muszkarol.recanta.compliance.domain;

import java.time.Instant;

/** A step taken to address the breach, for Art. 33(3)(d). */
public record Measure(Instant at, String description) {}
