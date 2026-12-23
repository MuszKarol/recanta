package io.github.muszkarol.recanta.compliance.domain;

import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * One recall event kept as evidence. An ACK names only its revocation, so its {@code recallId} may be unknown when
 * it arrives; {@code revocationId} links it to the recall through the matching REVOCATION_ISSUED entry.
 */
public record TimelineEntry(
        String eventId,
        String tenantId,
        @Nullable String recallId,
        @Nullable String revocationId,
        TimelineKind kind,
        Instant at,
        String actorId,
        Map<String, String> details) {

    public TimelineEntry {
        details = new TreeMap<>(details);
    }
}
