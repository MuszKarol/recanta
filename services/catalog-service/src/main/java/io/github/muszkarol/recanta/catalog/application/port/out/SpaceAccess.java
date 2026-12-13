package io.github.muszkarol.recanta.catalog.application.port.out;

import java.util.Set;

/** Human roles on spaces: owner, steward, editor, viewer, auditor. */
public interface SpaceAccess {

    boolean has(String userId, String role, String spaceId);

    Set<String> spacesWith(String userId, String role);

    void grant(String userId, String role, String spaceId);

    void revoke(String userId, String role, String spaceId);
}
