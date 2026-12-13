package io.github.muszkarol.recanta.retrieval.application.port.out;

import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Relationships kept in OpenFGA. */
public interface AccessGraph {

    /** Spaces where the agent is {@code consumer} through a grant that has not expired. */
    Set<String> consumerSpaces(String agentId);

    Set<String> viewerSpaces(String userId);

    boolean isSteward(String userId, String spaceId);

    /** Sets the agent's {@code consumer} relation on the space to expire at {@code expiresAt}, or removes it. */
    void setConsumer(String agentId, String spaceId, @Nullable Instant expiresAt);
}
