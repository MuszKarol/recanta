package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.SpaceStatusChanged;
import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import java.util.ArrayList;
import java.util.List;

/** Applies kill-switch events; the index status update by indexing-service may arrive later than these. */
public class ContainmentService {

    private final ContainmentStore store;

    public ContainmentService(ContainmentStore store) {
        this.store = store;
    }

    public void onRecalled(KnowledgeRecalled e) {
        List<String> items = new ArrayList<>(e.versionIds());
        items.addAll(e.chunkIds());
        store.markRecalled(e.tenantId(), e.recallId(), items, e.recalledAt());
        if (e.freezeSpaces()) {
            for (String spaceId : e.spaceIds()) {
                store.setFrozen(e.tenantId(), spaceId, true, "recall " + e.recallId(), e.recalledAt());
            }
        }
    }

    public void onSpaceStatus(SpaceStatusChanged e) {
        store.setFrozen(e.tenantId(), e.spaceId(), e.frozen(), e.reason(), e.changedAt());
    }
}
