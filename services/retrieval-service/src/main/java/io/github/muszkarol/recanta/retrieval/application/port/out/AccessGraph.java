package io.github.muszkarol.recanta.retrieval.application.port.out;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;

/** Relationships kept in OpenFGA. */
public interface AccessGraph {

    /** Spaces where the agent is {@code consumer} through a grant that has not expired. */
    Set<String> consumerSpaces(String agentId);

    Set<String> viewerSpaces(String userId);

    boolean isSteward(String userId, String spaceId);

    void addConsumer(String agentId, Collection<String> spaceIds, Instant expiresAt);

    void removeConsumer(String agentId, Collection<String> spaceIds);
}
