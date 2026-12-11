package io.github.muszkarol.recanta.access.domain;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/** Deny by default: a request may read only the spaces listed here, each up to its level. */
public record Decision(List<SpaceDecision> spaces, @Nullable DenialReason denialReason) {

    public Decision {
        spaces = spaces.stream().sorted(Comparator.comparing(SpaceDecision::spaceId)).toList();
    }

    public static Decision deny(DenialReason reason) {
        return new Decision(List.of(), reason);
    }

    public boolean allowed() {
        return !spaces.isEmpty();
    }

    public int maxLevel() {
        return spaces.stream().mapToInt(SpaceDecision::maxLevel).max().orElse(-1);
    }

    /**
     * For each candidate space, the grant with the highest level wins. Without any allowed space the reason is the
     * first denial the policy gave for a live grant, or NO_GRANT when no live grant covers the spaces.
     */
    public static Decision select(Collection<String> candidates, List<GrantView> grants,
            Map<String, PolicyVerdict> verdicts) {
        Map<String, SpaceDecision> best = new TreeMap<>();
        DenialReason firstReason = null;
        for (String spaceId : candidates.stream().sorted().toList()) {
            for (GrantView grant : grants) {
                if (!grant.covers(spaceId)) {
                    continue;
                }
                PolicyVerdict verdict = verdicts.getOrDefault(grant.id(), PolicyVerdict.deny(DenialReason.NO_GRANT));
                if (verdict.allowed()) {
                    SpaceDecision current = best.get(spaceId);
                    if (current == null || verdict.maxLevel() > current.maxLevel()) {
                        best.put(spaceId, new SpaceDecision(spaceId, verdict.maxLevel(), grant.id(),
                                grant.anonymization(), grant.maxChunks()));
                    }
                } else if (firstReason == null && verdict.reason() != DenialReason.NO_GRANT) {
                    firstReason = verdict.reason();
                }
            }
        }
        if (best.isEmpty()) {
            return deny(firstReason == null ? DenialReason.NO_GRANT : firstReason);
        }
        return new Decision(List.copyOf(best.values()), null);
    }
}
