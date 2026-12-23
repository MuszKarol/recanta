package io.github.muszkarol.recanta.compliance.domain;

import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import java.time.Instant;

/** @param late decided after the 72-hour deadline */
public record Decision(BreachDecision decision, String justification, String decidedBy, Instant decidedAt,
        boolean late) {}
