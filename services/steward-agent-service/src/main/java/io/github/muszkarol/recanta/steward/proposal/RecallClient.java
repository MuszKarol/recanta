package io.github.muszkarol.recanta.steward.proposal;

import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;

public interface RecallClient {

    /** Opens an OUTDATED recall of the old version; recall-service computes its reach and asks for review. */
    String openOutdated(String tenantId, String oldVersionId, String newVersionId, Severity severity, String reason,
            Instant from);
}
