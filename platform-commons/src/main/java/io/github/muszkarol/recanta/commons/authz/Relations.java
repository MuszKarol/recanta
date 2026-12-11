package io.github.muszkarol.recanta.commons.authz;

import java.util.Collection;
import java.util.Set;

/** Relationship-based access control (OpenFGA). Object ids are fully qualified, e.g. {@code space:spc_1}. */
public interface Relations {

    boolean check(String user, String relation, String object);

    /** Ids (without the type prefix) of objects of {@code type} the user has {@code relation} to. */
    Set<String> listObjects(String user, String relation, String type);

    /** Writing a tuple that already exists with the same condition is a no-op. */
    void write(Collection<RelationTuple> tuples);

    /** Deleting a tuple that does not exist is a no-op. */
    void delete(Collection<RelationTuple> tuples);
}
