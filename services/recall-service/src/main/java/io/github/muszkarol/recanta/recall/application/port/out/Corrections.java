package io.github.muszkarol.recanta.recall.application.port.out;

import java.util.List;

/** Corrected answers that a steward approved in steward-agent-service. */
public interface Corrections {

    record Correction(String answerId, String text) {}

    record Approved(String runId, String recallId, List<Correction> corrections) {

        public Approved {
            corrections = corrections == null ? List.of() : List.copyOf(corrections);
        }
    }

    Approved approved(String tenantId, String runId);
}
