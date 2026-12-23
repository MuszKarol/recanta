package com.recanta.steward.proposal;

import com.recanta.contracts.model.Severity;
import java.time.Instant;

public interface RecallClient {

    /** Opens an OUTDATED recall of the old version; recall-service computes its reach and asks for review. */
    String openOutdated(String tenantId, String oldVersionId, String newVersionId, Severity severity, String reason,
            Instant from);
}
