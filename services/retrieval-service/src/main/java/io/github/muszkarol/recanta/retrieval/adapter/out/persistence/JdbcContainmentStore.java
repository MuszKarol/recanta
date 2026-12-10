package io.github.muszkarol.recanta.retrieval.adapter.out.persistence;

import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcContainmentStore implements ContainmentStore {

    private final JdbcClient jdbc;

    JdbcContainmentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<String> frozenSpaces(String tenantId, Collection<String> spaceIds) {
        if (spaceIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql("SELECT space_id FROM frozen_space WHERE tenant_id = :tenant AND space_id IN (:ids)")
                .param("tenant", tenantId).param("ids", spaceIds).query(String.class).list());
    }

    @Override
    public void setFrozen(String tenantId, String spaceId, boolean frozen, String reason, Instant at) {
        if (frozen) {
            jdbc.sql("""
                    INSERT INTO frozen_space (tenant_id, space_id, reason, frozen_at) VALUES (:tenant, :space, :reason, :at)
                    ON CONFLICT (tenant_id, space_id) DO NOTHING
                    """)
                    .param("tenant", tenantId).param("space", spaceId).param("reason", reason)
                    .param("at", Timestamp.from(at)).update();
        } else {
            jdbc.sql("DELETE FROM frozen_space WHERE tenant_id = :tenant AND space_id = :space")
                    .param("tenant", tenantId).param("space", spaceId).update();
        }
    }

    @Override
    public void markRecalled(String tenantId, String recallId, Collection<String> itemIds, Instant at) {
        for (String id : itemIds) {
            jdbc.sql("""
                    INSERT INTO recalled_item (tenant_id, item_id, recall_id, recalled_at) VALUES (:tenant, :id, :recall, :at)
                    ON CONFLICT (tenant_id, item_id) DO NOTHING
                    """)
                    .param("tenant", tenantId).param("id", id).param("recall", recallId)
                    .param("at", Timestamp.from(at)).update();
        }
    }

    @Override
    public Set<String> recalled(String tenantId, Collection<String> itemIds) {
        if (itemIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql("SELECT item_id FROM recalled_item WHERE tenant_id = :tenant AND item_id IN (:ids)")
                .param("tenant", tenantId).param("ids", itemIds).query(String.class).list());
    }
}
