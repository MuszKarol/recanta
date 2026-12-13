package io.github.muszkarol.recanta.retrieval.adapter.out.authz;

import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessGraph;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
class RelationsAccessGraph implements AccessGraph {

    private final Relations relations;

    RelationsAccessGraph(Relations relations) {
        this.relations = relations;
    }

    @Override
    public Set<String> consumerSpaces(String agentId) {
        return relations.listObjects(RelationTuple.agent(agentId), "consumer", "space");
    }

    @Override
    public Set<String> viewerSpaces(String userId) {
        return relations.listObjects(RelationTuple.user(userId), "viewer", "space");
    }

    @Override
    public boolean isSteward(String userId, String spaceId) {
        return relations.check(RelationTuple.user(userId), "steward", RelationTuple.space(spaceId));
    }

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
