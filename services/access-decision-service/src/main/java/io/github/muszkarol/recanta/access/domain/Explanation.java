package io.github.muszkarol.recanta.access.domain;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Why an agent, acting for a user or on its own, may or may not read a space or a document in it.
 *
 * @param relationshipPath      the OpenFGA relations found, one line each, such as {@code agent:bot consumer space:spc_1}
 * @param documentClassification -1 when no document was named or it is not known
 */
public record Explanation(
        boolean allowed,
        @Nullable DenialReason denialReason,
        String spaceId,
        int maxLevel,
        int documentClassification,
        List<String> relationshipPath,
        List<GrantOutcome> grants,
        String policyResult) {

    public Explanation {
        relationshipPath = List.copyOf(relationshipPath);
        grants = List.copyOf(grants);
    }

    public record GrantOutcome(String grantId, String status, int maxLevel, @Nullable DenialReason reason) {}
}
