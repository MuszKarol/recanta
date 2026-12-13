package io.github.muszkarol.recanta.commons.authz;

import java.util.Collection;
import java.util.Set;

/** Relationship-based access control (OpenFGA). Object ids are fully qualified, e.g. {@code space:spc_1}. */
public interface Relations {

    boolean check(String user, String relation, String object);

    /** Ids (without the type prefix) of objects of {@code type} the user has {@code relation} to. */
    Set<String> listObjects(String user, String relation, String type);

    void write(Collection<RelationTuple> tuples);

    void delete(Collection<RelationTuple> tuples);
}
