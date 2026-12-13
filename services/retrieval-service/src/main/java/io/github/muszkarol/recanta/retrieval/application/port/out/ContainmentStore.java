package io.github.muszkarol.recanta.retrieval.application.port.out;

import java.time.Instant;
import java.util.Collection;
import java.util.Set;

/** Kill-switch state: frozen spaces and recalled versions or chunks, checked on every request. */
public interface ContainmentStore {

    Set<String> frozenSpaces(String tenantId, Collection<String> spaceIds);

    void setFrozen(String tenantId, String spaceId, boolean frozen, String reason, Instant at);

    void markRecalled(String tenantId, String recallId, Collection<String> itemIds, Instant at);

    /** Which of the given version or chunk ids were recalled. */
    Set<String> recalled(String tenantId, Collection<String> itemIds);
}
