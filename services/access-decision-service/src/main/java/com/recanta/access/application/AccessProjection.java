package com.recanta.access.application;

import com.recanta.access.application.port.AccessState.PublishedDocument;
import com.recanta.access.application.port.AccessState;
import com.recanta.access.domain.GrantView;
import com.recanta.contracts.events.AgentChanged;
import com.recanta.contracts.events.GrantChanged;
import com.recanta.contracts.events.KnowledgeRecalled;
import com.recanta.contracts.events.SpaceStatusChanged;
import com.recanta.contracts.events.VersionPublished;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

/** Keeps the copies decisions read. Every handler is idempotent and a stale event never wins. */
@Transactional
public class AccessProjection {

    private final AccessState state;
    private final SpaceCache cache;

    public AccessProjection(AccessState state, SpaceCache cache) {
        this.state = state;
        this.cache = cache;
    }

    /** Returns whether the event carried terms to store. */
    public boolean on(GrantChanged e) {
        GrantChanged.GrantSnapshot s = e.grant();
        if (s == null) {
            return false;
        }
        state.saveGrant(new GrantView(e.grantId(), e.tenantId(), e.agentId(), Set.copyOf(e.spaceIds()),
                Set.copyOf(s.purposes()), s.maxLevel(), s.anonymization(), Set.copyOf(s.allowedModels()),
                s.maxChunks(), s.expiresAt(), s.status(), s.statusReason(), s.updatedAt()));
        return true;
    }

    public void on(AgentChanged e) {
        state.saveAgent(e.tenantId(), e.agentId(), e.status(), e.version());
    }

    public void on(SpaceStatusChanged e) {
        state.setFrozen(e.tenantId(), e.spaceId(), e.frozen(), e.reason(), e.changedAt());
    }

    public void on(KnowledgeRecalled e) {
        if (e.freezeSpaces()) {
            for (String spaceId : e.spaceIds()) {
                state.setFrozen(e.tenantId(), spaceId, true, "recall " + e.recallId(), e.recalledAt());
            }
        }
    }

    public void on(VersionPublished e) {
        state.saveDocument(new PublishedDocument(e.tenantId(), e.documentId(), e.spaceId(), e.versionId(),
                e.classification(), e.publishedAt()));
    }

    public void clearCache() {
        cache.invalidateAll();
    }
}
