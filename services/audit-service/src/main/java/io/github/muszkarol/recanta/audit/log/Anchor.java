package io.github.muszkarol.recanta.audit.log;

import java.net.URI;
import java.time.Instant;

/** A batch of the chain copied to the WORM bucket; its last hash pins every entry before it. */
public record Anchor(String tenantId, long firstSeq, long lastSeq, String lastHash, String batchSha256,
        URI manifestUri, Instant anchoredAt) {}
