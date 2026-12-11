package io.github.muszkarol.recanta.steward.proposal;

public enum Outcome {
    /** A recall was opened and waits for review. */
    PROPOSED,
    /** A reviewer approved the proposed recall. */
    ACCEPTED,
    /** A reviewer rejected or cancelled it. */
    REJECTED,
    /** The change was cosmetic. */
    COSMETIC,
    /** Material, but nobody cited the old version in the window. */
    NO_REACH,
    /** No text changed. */
    UNCHANGED,
    /** The text of one of the versions is not known. */
    SKIPPED;

    public boolean decidedByReviewer() {
        return this == ACCEPTED || this == REJECTED;
    }
}
