package io.github.muszkarol.recanta.retrieval.domain;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Contextual rule from {@code policy/recanta/retrieval.rego}, for the MVP mode: the highest classification a request
 * may see is the lower of the grant limit and the model cap. Local models may read everything, external ones at most
 * Internal.
 */
public final class AccessPolicy {

    public static final int LOCAL_MODEL_CAP = 3;
    public static final int EXTERNAL_MODEL_CAP = 1;

    private AccessPolicy() {}

    public static PolicyDecision maxLevel(Grant grant, @Nullable String purpose, ModelUse model, Instant now) {
        if (!grant.isActive(now)) {
            return PolicyDecision.deny(DenialReason.NO_GRANT);
        }
        if (purpose == null || !grant.purposes().contains(purpose)) {
            return PolicyDecision.deny(DenialReason.PURPOSE_NOT_ALLOWED);
        }
        if (!grant.allowedModels().isEmpty()
                && (model.modelId() == null || !grant.allowedModels().contains(model.modelId()))) {
            return PolicyDecision.deny(DenialReason.MODEL_NOT_ALLOWED);
        }
        int cap = model.hosting() == ModelHosting.LOCAL ? LOCAL_MODEL_CAP : EXTERNAL_MODEL_CAP;
        return PolicyDecision.allow(Math.min(grant.maxLevel(), cap));
    }
}
