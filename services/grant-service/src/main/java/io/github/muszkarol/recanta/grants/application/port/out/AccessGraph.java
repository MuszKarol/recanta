package io.github.muszkarol.recanta.grants.application.port.out;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Relationships kept in OpenFGA. */
public interface AccessGraph {

    boolean isSteward(String userId, String spaceId);

    /** Sets the agent's {@code consumer} relation on the space to expire at {@code expiresAt}, or removes it. */
    void setConsumer(String agentId, String spaceId, @Nullable Instant expiresAt);
}
