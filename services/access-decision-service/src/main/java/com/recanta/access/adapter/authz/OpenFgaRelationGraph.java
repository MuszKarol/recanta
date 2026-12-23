package com.recanta.access.adapter.authz;

import com.recanta.access.application.port.RelationGraph;
import com.recanta.commons.authz.RelationTuple;
import com.recanta.commons.authz.Relations;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class OpenFgaRelationGraph implements RelationGraph {

    private static final List<String> VIEWER_ROLES = List.of("owner", "steward", "editor", "viewer");

    private final Relations relations;

    OpenFgaRelationGraph(Relations relations) {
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
    public boolean isConsumer(String agentId, String spaceId) {
        return relations.check(RelationTuple.agent(agentId), "consumer", RelationTuple.space(spaceId));
    }

    @Override
    public Optional<String> viewerRole(String userId, String spaceId) {
        String user = RelationTuple.user(userId);
        String space = RelationTuple.space(spaceId);
        return VIEWER_ROLES.stream().filter(role -> relations.check(user, role, space)).findFirst();
    }

    @Override
    public boolean mayInspect(String userId, String spaceId) {
        String user = RelationTuple.user(userId);
        String space = RelationTuple.space(spaceId);
        return relations.check(user, "steward", space) || relations.check(user, "auditor", space);
    }
}
