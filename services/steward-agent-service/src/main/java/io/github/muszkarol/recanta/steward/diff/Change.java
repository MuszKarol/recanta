package io.github.muszkarol.recanta.steward.diff;

import org.jspecify.annotations.Nullable;

/** One changed sentence: removed, added, or rewritten (both sides). */
public record Change(Kind kind, @Nullable String before, @Nullable String after) {

    public enum Kind { ADDED, REMOVED, MODIFIED }

    public static Change added(String after) {
        return new Change(Kind.ADDED, null, after);
    }

    public static Change removed(String before) {
        return new Change(Kind.REMOVED, before, null);
    }

    public static Change modified(String before, String after) {
        return new Change(Kind.MODIFIED, before, after);
    }
}
