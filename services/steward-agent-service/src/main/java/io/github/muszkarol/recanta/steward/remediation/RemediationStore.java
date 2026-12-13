package io.github.muszkarol.recanta.steward.remediation;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface RemediationStore {

    /** False when the recall already has a run. */
    boolean insert(RemediationRun run);

    /** Takes one due queued run and leases it, so a second worker skips it. */
    Optional<RemediationRun> claimDue(Instant now, Duration lease);

    void extendLease(String runId, Instant until);

    void save(RemediationRun run);

    Optional<RemediationRun> find(String tenantId, String runId);

    List<RemediationRun> forRecall(String tenantId, String recallId);

    List<RemediationRun> recent(String tenantId, int limit);

    /** Keeps the first item stored for an answer, so a retried run does not redo finished answers. */
    void insert(RemediationItem item);

    Set<String> answered(String runId);

    List<RemediationItem> items(String runId);

    boolean exclude(String runId, String answerId, boolean excluded);
}
