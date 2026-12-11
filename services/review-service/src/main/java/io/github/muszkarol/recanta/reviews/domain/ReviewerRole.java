package io.github.muszkarol.recanta.reviews.domain;

import org.jspecify.annotations.Nullable;

/**
 * One way to qualify as a reviewer, as the owner of the item defines it.
 *
 * @param relation an OpenFGA relation the reviewer must hold on every space of the item
 * @param scope    a scope the reviewer's token must carry
 */
public record ReviewerRole(String name, @Nullable String relation, @Nullable String scope) {

    public ReviewerRole {
        if (relation == null && scope == null) {
            throw new IllegalArgumentException("Role " + name + " names neither a relation nor a scope");
        }
    }
}
