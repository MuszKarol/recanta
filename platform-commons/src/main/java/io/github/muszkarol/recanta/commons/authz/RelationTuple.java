package io.github.muszkarol.recanta.commons.authz;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A Zanzibar-style relationship, e.g. {@code user:u1 steward space:spc_1}.
 *
 * @param expiresAt set for agent grants; becomes the {@code active_grant} condition context
 */
public record RelationTuple(String user, String relation, String object, @Nullable Instant expiresAt) {

    public RelationTuple {
        Objects.requireNonNull(user, "user");
        Objects.requireNonNull(relation, "relation");
        Objects.requireNonNull(object, "object");
    }

    public static RelationTuple of(String user, String relation, String object) {
        return new RelationTuple(user, relation, object, null);
    }

    public static String user(String id) {
        return "user:" + id;
    }

    public static String agent(String id) {
        return "agent:" + id;
    }

    public static String space(String id) {
        return "space:" + id;
    }
}
