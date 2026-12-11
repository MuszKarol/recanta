package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.retrieval.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import io.github.muszkarol.recanta.retrieval.domain.GrantStatus;
import java.util.Set;

/** With grants in grant-service, keeps the copy the hot path reads; events without terms are ignored. */
public class GrantProjection {

    private final GrantRepository grants;

    public GrantProjection(GrantRepository grants) {
        this.grants = grants;
    }

    /** Returns whether the event carried terms to store. */
    public boolean on(GrantChanged e) {
        GrantChanged.GrantSnapshot s = e.grant();
        if (s == null) {
            return false;
        }
        grants.save(new Grant(e.grantId(), e.tenantId(), e.agentId(), Set.copyOf(e.spaceIds()),
                Set.copyOf(s.purposes()), s.maxLevel(), Anonymization.valueOf(s.anonymization()),
                Set.copyOf(s.allowedModels()), s.maxChunks(), s.expiresAt(), GrantStatus.valueOf(s.status()),
                s.requestedBy(), s.approvals(), s.statusReason(), s.createdAt(), s.updatedAt()));
        return true;
    }
}
