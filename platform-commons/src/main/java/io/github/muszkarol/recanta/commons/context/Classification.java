package io.github.muszkarol.recanta.commons.context;

/** Data classification levels; chunks and vectors inherit the level of their source document. */
public enum Classification {
    PUBLIC(0),
    INTERNAL(1),
    CONFIDENTIAL(2),
    RESTRICTED(3);

    private final int level;

    Classification(int level) {
        this.level = level;
    }

    public int level() {
        return level;
    }

    public boolean requiresHumanReview() {
        return level >= CONFIDENTIAL.level;
    }

    public boolean atMost(int maxLevel) {
        return level <= maxLevel;
    }

    public static Classification ofLevel(int level) {
        for (Classification c : values()) {
            if (c.level == level) {
                return c;
            }
        }
        throw new IllegalArgumentException("Unknown classification level: " + level);
    }
}
