package io.github.muszkarol.recanta.access.application.port;

import io.github.muszkarol.recanta.access.domain.GrantView;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Copies of the state other services own, kept from their events and read on every decision. */
public interface AccessState {

    List<GrantView> grants(String tenantId, String agentId);

    /** Stores the grant unless a newer state of it is already known. */
    void saveGrant(GrantView grant);

    Optional<String> agentStatus(String tenantId, String agentId);

    void saveAgent(String tenantId, String agentId, String status, long version);

    Set<String> frozenSpaces(String tenantId, Collection<String> spaceIds);

    void setFrozen(String tenantId, String spaceId, boolean frozen, String reason, Instant at);

    Optional<PublishedDocument> document(String tenantId, String documentId);

    void saveDocument(PublishedDocument document);

    record PublishedDocument(String tenantId, String documentId, String spaceId, String versionId, int classification,
            Instant publishedAt) {}
}
