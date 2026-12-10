package io.github.muszkarol.recanta.retrieval.adapter.out.authz;

import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessGraph;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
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
    public void addConsumer(String agentId, Collection<String> spaceIds, Instant expiresAt) {
        relations.write(spaceIds.stream().map(s -> new RelationTuple(RelationTuple.agent(agentId), "consumer",
                RelationTuple.space(s), expiresAt)).toList());
    }

    @Override
    public void removeConsumer(String agentId, Collection<String> spaceIds) {
        relations.delete(spaceIds.stream().map(s -> RelationTuple.of(RelationTuple.agent(agentId), "consumer",
                RelationTuple.space(s))).toList());
    }
}
