package io.github.muszkarol.recanta.reviews.adapter.authz;

import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.reviews.application.port.out.ReviewerDirectory;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class RelationsReviewerDirectory implements ReviewerDirectory {

    private final Relations relations;

    RelationsReviewerDirectory(Relations relations) {
        this.relations = relations;
    }

    @Override
    public Set<String> spacesWith(String userId, String relation) {
        return relations.listObjects(RelationTuple.user(userId), relation, "space");
    }
}
