package io.github.muszkarol.recanta.grants.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Agreement between people and an agent: which spaces, for what purposes, up to which classification,
 * in what form and until when. Grants above Internal need two approvers, and nobody approves their own request.
 *
 * @param renewalOf the grant this one renews; activating it revokes that grant
 */
public record Grant(
        String id,
        String tenantId,
        String agentId,
        Set<String> spaceIds,
        Set<String> purposes,
        int maxLevel,
        Anonymization anonymization,
        Set<String> allowedModels,
        int maxChunks,
        Instant expiresAt,
        GrantStatus status,
        String requestedBy,
        List<String> approvals,
        @Nullable String statusReason,
        @Nullable String renewalOf,
        Instant createdAt,
        Instant updatedAt) {

    public static final int CONFIDENTIAL = 2;
    public static final int MAX_CHUNKS_LIMIT = 50;

    public Grant {
        spaceIds = Set.copyOf(spaceIds);
        purposes = Set.copyOf(purposes);
        allowedModels = Set.copyOf(allowedModels);
        approvals = List.copyOf(approvals);
    }

    public static Grant request(String id, String tenantId, String agentId, Set<String> spaceIds,
            Set<String> purposes, int maxLevel, Anonymization anonymization, Set<String> allowedModels,
            int maxChunks, Instant expiresAt, String requestedBy, Instant now) {
        if (spaceIds.isEmpty() || purposes.isEmpty()) {
            throw invalid("A grant needs at least one space and one purpose");
        }
        if (maxLevel < 0 || maxLevel > 3) {
            throw invalid("maxLevel must be between 0 and 3");
        }
        if (maxChunks < 1 || maxChunks > MAX_CHUNKS_LIMIT) {
            throw invalid("maxChunks must be between 1 and " + MAX_CHUNKS_LIMIT);
        }
        if (!expiresAt.isAfter(now)) {
            throw invalid("expiresAt must be in the future");
        }
        return new Grant(id, tenantId, agentId, spaceIds, purposes, maxLevel, anonymization, allowedModels,
                maxChunks, expiresAt, GrantStatus.PENDING, requestedBy, List.of(), null, null, now, now);
    }

    /** Same terms with a new expiry, approved again from scratch. */
    public Grant renewal(String newId, Instant newExpiresAt, String requester, Instant now) {
        if (status == GrantStatus.PENDING || status == GrantStatus.REVOKED) {
            throw conflict("Grant " + id + " is " + status + " and cannot be renewed");
        }
        if (!newExpiresAt.isAfter(expiresAt)) {
            throw invalid("A renewal must expire after " + expiresAt);
        }
        Grant next = request(newId, tenantId, agentId, spaceIds, purposes, maxLevel, anonymization, allowedModels,
                maxChunks, newExpiresAt, requester, now);
        return new Grant(next.id, tenantId, agentId, spaceIds, purposes, maxLevel, anonymization, allowedModels,
                maxChunks, newExpiresAt, GrantStatus.PENDING, requester, List.of(), null, id, now, now);
    }

    public int requiredApprovals() {
        return maxLevel >= CONFIDENTIAL ? 2 : 1;
    }

    public Grant approve(String approverId, Instant now) {
        if (status != GrantStatus.PENDING) {
            throw conflict("Grant " + id + " is " + status);
        }
        if (approverId.equals(requestedBy)) {
            throw new GrantException(GrantException.Code.FORBIDDEN, "The requester cannot approve their own grant");
        }
        if (approvals.contains(approverId)) {
            throw conflict("Already approved by " + approverId);
        }
        if (!expiresAt.isAfter(now)) {
            throw conflict("Grant " + id + " has expired");
        }
        List<String> next = new ArrayList<>(approvals);
        next.add(approverId);
        GrantStatus nextStatus = next.size() >= requiredApprovals() ? GrantStatus.ACTIVE : GrantStatus.PENDING;
        return with(nextStatus, next, null, now);
    }

    public Grant revoke(String reason, Instant now) {
        if (status.isFinal()) {
            throw conflict("Grant " + id + " is already " + status);
        }
        return with(GrantStatus.REVOKED, approvals, reason, now);
    }

    public Grant suspend(String reason, Instant now) {
        if (status != GrantStatus.ACTIVE) {
            throw conflict("Only an active grant can be suspended");
        }
        return with(GrantStatus.SUSPENDED, approvals, reason, now);
    }

    public Grant reinstate(Instant now) {
        if (status != GrantStatus.SUSPENDED) {
            throw conflict("Only a suspended grant can be reinstated");
        }
        if (!expiresAt.isAfter(now)) {
            throw conflict("Grant " + id + " has expired");
        }
        return with(GrantStatus.ACTIVE, approvals, null, now);
    }

    public Grant expire(Instant now) {
        if (status.isFinal() || expiresAt.isAfter(now)) {
            throw conflict("Grant " + id + " has not expired");
        }
        return with(GrantStatus.EXPIRED, approvals, "expired at " + expiresAt, now);
    }

    public boolean isActive(Instant now) {
        return status == GrantStatus.ACTIVE && now.isBefore(expiresAt);
    }

    /** Whether the agent currently holds the OpenFGA consumer relation through this grant. */
    public boolean holdsConsumerRelation() {
        return status == GrantStatus.ACTIVE || status == GrantStatus.SUSPENDED;
    }

    public boolean covers(String spaceId) {
        return spaceIds.contains(spaceId);
    }

    public boolean suspendedFor(String reason) {
        return status == GrantStatus.SUSPENDED && reason.equals(statusReason);
    }

    /**
     * OpenFGA keeps one {@code consumer} tuple per agent and space, so its expiry is the latest of the agent's
     * grants that hold the relation there; empty when none does.
     */
    public static Optional<Instant> consumerExpiry(Collection<Grant> agentGrants, String spaceId) {
        return agentGrants.stream().filter(g -> g.holdsConsumerRelation() && g.covers(spaceId))
                .map(Grant::expiresAt).max(Comparator.naturalOrder());
    }

    private Grant with(GrantStatus nextStatus, List<String> nextApprovals, @Nullable String reason, Instant now) {
        return new Grant(id, tenantId, agentId, spaceIds, purposes, maxLevel, anonymization, allowedModels,
                maxChunks, expiresAt, nextStatus, requestedBy, nextApprovals, reason, renewalOf, createdAt, now);
    }

    private static GrantException invalid(String message) {
        return new GrantException(GrantException.Code.INVALID, message);
    }

    private static GrantException conflict(String message) {
        return new GrantException(GrantException.Code.CONFLICT, message);
    }
}
