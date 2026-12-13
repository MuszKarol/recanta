package io.github.muszkarol.recanta.grants.adapter.authz;

import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.grants.application.port.out.AccessGraph;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
class RelationsAccessGraph implements AccessGraph {

    private final Relations relations;

    RelationsAccessGraph(Relations relations) {
        this.relations = relations;
    }

    @Override
    public boolean isSteward(String userId, String spaceId) {
        return relations.check(RelationTuple.user(userId), "steward", RelationTuple.space(spaceId));
    }

    /** OpenFGA refuses to change a tuple's condition in place, so the tuple is deleted and written again. */
    @Override
    public void setConsumer(String agentId, String spaceId, @Nullable Instant expiresAt) {
        String agent = RelationTuple.agent(agentId);
        String space = RelationTuple.space(spaceId);
        relations.delete(List.of(RelationTuple.of(agent, "consumer", space)));
        if (expiresAt != null) {
            relations.write(List.of(new RelationTuple(agent, "consumer", space, expiresAt)));
        }
    }
}
