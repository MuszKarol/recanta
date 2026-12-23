package io.github.muszkarol.recanta.recall.domain;

/** Recall lifecycle; the single decision is the approval between ASSESSED and APPROVED. */
public enum RecallStatus {
    /** Opened by a steward or the DPO; nothing has changed yet. */
    OPENED,
    /** Reach computed (dry run); waiting for approval. */
    ASSESSED,
    APPROVED,
    /** Knowledge blocked in catalog, index and retrieval. */
    CONTAINED,
    /** Notifications drafted; waiting for the steward to approve them. */
    NOTIFYING,
    /** Waiting for agent acknowledgements and read confirmations. */
    MONITORING,
    CLOSED,
    CANCELLED;

    public boolean isFinal() {
        return this == CLOSED || this == CANCELLED;
    }
}
