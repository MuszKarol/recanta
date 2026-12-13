package io.github.muszkarol.recanta.reviews.application.port.out;

import java.util.Set;

public interface ReviewerDirectory {

    /** The spaces on which the user holds the relation. */
    Set<String> spacesWith(String userId, String relation);
}
