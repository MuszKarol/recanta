package io.github.muszkarol.recanta.reviews.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.reviews.application.port.out.ReviewerDirectory;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewerRole;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which of an item's roles one caller holds. Looks each relation up once, so a whole page costs a few calls. */
final class Eligibility {

    private final CallerContext caller;
    private final ReviewerDirectory directory;
    private final Map<String, Set<String>> spacesByRelation = new HashMap<>();

    Eligibility(CallerContext caller, ReviewerDirectory directory) {
        this.caller = caller;
        this.directory = directory;
    }

    List<ReviewerRole> rolesFor(ReviewItem item) {
        if (caller.isDelegated()) {
            return List.of();
        }
        return item.eligibleReviewers().stream().filter(role -> holds(role, item)).toList();
    }

    private boolean holds(ReviewerRole role, ReviewItem item) {
        if (role.scope() != null && !caller.hasScope(role.scope())) {
            return false;
        }
        if (role.relation() == null) {
            return true;
        }
        if (item.spaceIds().isEmpty()) {
            return false;
        }
        Set<String> spaces = spacesByRelation.computeIfAbsent(role.relation(),
                relation -> directory.spacesWith(caller.subjectId(), relation));
        return spaces.containsAll(item.spaceIds());
    }
}
