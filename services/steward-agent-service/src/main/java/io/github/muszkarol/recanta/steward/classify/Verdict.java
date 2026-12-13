package io.github.muszkarol.recanta.steward.classify;

import java.util.Set;

public record Verdict(boolean material, Set<Reason> reasons, String justification) {

    public Verdict {
        reasons = Set.copyOf(reasons);
    }
}
