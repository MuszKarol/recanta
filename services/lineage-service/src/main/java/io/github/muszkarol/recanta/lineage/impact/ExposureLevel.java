package io.github.muszkarol.recanta.lineage.impact;

/** How far recalled knowledge travelled to a party; declared from lowest to highest. */
public enum ExposureLevel {
    /** The model saw the fragment, no proof of use. */
    RETRIEVED,
    /** The fragment was used in an answer. */
    CITED,
    /** The answer reached a person. */
    DELIVERED,
    /** The answer went into an artifact or came back as knowledge. */
    PROPAGATED;

    public ExposureLevel max(ExposureLevel other) {
        return compareTo(other) >= 0 ? this : other;
    }
}
