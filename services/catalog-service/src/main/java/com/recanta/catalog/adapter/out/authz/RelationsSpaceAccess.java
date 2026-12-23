package com.recanta.catalog.adapter.out.authz;

import static com.recanta.commons.authz.RelationTuple.space;
import static com.recanta.commons.authz.RelationTuple.user;

import com.recanta.catalog.application.port.out.SpaceAccess;
import com.recanta.commons.authz.RelationTuple;
import com.recanta.commons.authz.Relations;
import java.util.List;
import java.util.Set;

public class RelationsSpaceAccess implements SpaceAccess {

    private final Relations relations;

    public RelationsSpaceAccess(Relations relations) {
        this.relations = relations;
    }

    @Override
    public boolean has(String userId, String role, String spaceId) {
        return relations.check(user(userId), role, space(spaceId));
    }

    @Override
    public Set<String> spacesWith(String userId, String role) {
        return relations.listObjects(user(userId), role, "space");
    }

    @Override
    public void grant(String userId, String role, String spaceId) {
        relations.write(List.of(RelationTuple.of(user(userId), role, space(spaceId))));
    }

    @Override
    public void revoke(String userId, String role, String spaceId) {
        relations.delete(List.of(RelationTuple.of(user(userId), role, space(spaceId))));
    }
}
