package io.github.muszkarol.recanta.reviews.application.port.out;

import java.util.Set;

public interface ReviewerDirectory {

    Set<String> spacesWith(String userId, String relation);
}
