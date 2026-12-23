package io.github.muszkarol.recanta.steward.proposal;

import java.time.Instant;

public interface ReachClient {

    Reach reach(String tenantId, String versionId, Instant from);
}
