package io.github.muszkarol.recanta.access.domain;

import org.jspecify.annotations.Nullable;

/** The policy's answer for one grant: {@code maxLevel} -1 denies, with the reason. */
public record PolicyVerdict(int maxLevel, @Nullable DenialReason reason) {

    public static PolicyVerdict allow(int maxLevel) {
        return new PolicyVerdict(maxLevel, null);
    }

    public static PolicyVerdict deny(DenialReason reason) {
        return new PolicyVerdict(-1, reason);
    }

    public boolean allowed() {
        return maxLevel >= 0;
    }
}
