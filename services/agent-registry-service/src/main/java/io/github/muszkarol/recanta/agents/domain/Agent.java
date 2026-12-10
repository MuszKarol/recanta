package io.github.muszkarol.recanta.agents.domain;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * An AI agent known to Recanta. {@code agentId} is the Keycloak client id the agent authenticates with, so
 * traces, grants and revocations all name the same identity.
 *
 * @param purposes processing purposes declared for the agent; grants are issued per purpose
 * @param version  incremented on every change, for optimistic locking and event ordering
 */
public record Agent(
        String tenantId,
        String agentId,
        String name,
        String ownerId,
        List<String> purposes,
        AgentStatus status,
        @Nullable URI webhookUrl,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9._-]{1,62}");
    private static final Pattern PURPOSE = Pattern.compile("[a-z][a-z0-9_-]{1,40}");
    private static final int MAX_PURPOSES = 20;

    public Agent {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(status, "status");
        if (agentId == null || !ID.matcher(agentId).matches()) {
            throw new AgentException(AgentException.Code.INVALID, "Agent id must match " + ID.pattern());
        }
        if (name == null || name.isBlank() || name.length() > 120) {
            throw new AgentException(AgentException.Code.INVALID, "Name is required, at most 120 characters");
        }
        if (ownerId == null || ownerId.isBlank()) {
            throw new AgentException(AgentException.Code.INVALID, "Owner is required");
        }
        purposes = List.copyOf(purposes == null ? List.of() : purposes.stream().distinct().sorted().toList());
        if (purposes.size() > MAX_PURPOSES || purposes.stream().anyMatch(p -> !PURPOSE.matcher(p).matches())) {
            throw new AgentException(AgentException.Code.INVALID,
                    "At most " + MAX_PURPOSES + " purposes, each matching " + PURPOSE.pattern());
        }
    }

    public static Agent register(String tenantId, String agentId, String name, String ownerId, List<String> purposes,
            @Nullable URI webhookUrl, Instant now) {
        return new Agent(tenantId, agentId, name, ownerId, purposes, AgentStatus.ACTIVE, webhookUrl, 1, now, now);
    }

    public Agent update(String newName, String newOwnerId, List<String> newPurposes, @Nullable URI newWebhookUrl,
            Instant now) {
        requireChangeable();
        return new Agent(tenantId, agentId, newName, newOwnerId, newPurposes, status, newWebhookUrl, version + 1,
                createdAt, now);
    }

    public Agent withStatus(AgentStatus next, Instant now) {
        if (!status.canMoveTo(next)) {
            throw new AgentException(AgentException.Code.CONFLICT, "Agent " + agentId + " cannot go from " + status
                    + " to " + next);
        }
        return new Agent(tenantId, agentId, name, ownerId, purposes, next, webhookUrl, version + 1, createdAt, now);
    }

    private void requireChangeable() {
        if (status == AgentStatus.RETIRED) {
            throw new AgentException(AgentException.Code.CONFLICT, "Agent " + agentId + " is retired");
        }
    }
}
