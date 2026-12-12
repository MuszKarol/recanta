package io.github.muszkarol.recanta.ingestion.connector;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The link between a remote item and the document it was mirrored to.
 *
 * @param documentId  null while the item was never ingested (skipped before its first version)
 * @param fingerprint the last remote fingerprint handled, so an unchanged item is not fetched again
 */
public record SyncedItem(
        String sourceId,
        String externalId,
        @Nullable String documentId,
        String fingerprint,
        ItemState state,
        @Nullable String note,
        Instant syncedAt) {

    public enum ItemState { ACTIVE, SKIPPED, REMOVED }
}
