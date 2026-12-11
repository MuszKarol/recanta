package io.github.muszkarol.recanta.access.application.port;

import java.util.Optional;
import java.util.Set;

/** Relationships kept in OpenFGA. */
public interface RelationGraph {

    /** Spaces where the agent is {@code consumer} through a grant that has not expired. */
    Set<String> consumerSpaces(String agentId);

    Set<String> viewerSpaces(String userId);

    boolean isConsumer(String agentId, String spaceId);

    /** The strongest role the user holds on the space that implies {@code viewer}, if any. */
    Optional<String> viewerRole(String userId, String spaceId);

    /** Stewards and auditors of a space may ask why an agent sees it. */
    boolean mayInspect(String userId, String spaceId);
}
