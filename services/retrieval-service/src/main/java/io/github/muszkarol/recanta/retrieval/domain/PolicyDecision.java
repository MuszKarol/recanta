package io.github.muszkarol.recanta.retrieval.domain;

import org.jspecify.annotations.Nullable;

/** {@code maxLevel} is -1 when access is denied, with the reason. */
public record PolicyDecision(int maxLevel, @Nullable DenialReason reason) {

    public static PolicyDecision allow(int maxLevel) {
        return new PolicyDecision(maxLevel, null);
    }

    public static PolicyDecision deny(DenialReason reason) {
        return new PolicyDecision(-1, reason);
    }

    public boolean allowed() {
        return maxLevel >= 0;
    }
}
