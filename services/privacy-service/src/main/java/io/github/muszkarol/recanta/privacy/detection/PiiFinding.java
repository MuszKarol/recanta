package io.github.muszkarol.recanta.privacy.detection;

/** A detected entity; offsets are UTF-16 indexes into the analyzed text, end exclusive. */
public record PiiFinding(EntityType type, int start, int end, double confidence, String source) {

    public PiiFinding {
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("Invalid span " + start + ".." + end);
        }
    }

    public int length() {
        return end - start;
    }

    public boolean overlaps(PiiFinding other) {
        return start < other.end && other.start < end;
    }
}
