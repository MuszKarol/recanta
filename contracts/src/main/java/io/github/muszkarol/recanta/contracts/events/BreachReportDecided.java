package io.github.muszkarol.recanta.contracts.events;

import io.github.muszkarol.recanta.contracts.model.BreachDecision;
import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.time.Instant;

/** @param late true when decided after the 72-hour deadline; the report then states the reasons for the delay */
public record BreachReportDecided(
        String tenantId,
        String reportId,
        String recallId,
        int version,
        BreachRisk risk,
        BreachDecision decision,
        String decidedBy,
        boolean late,
        Instant decidedAt) {}
