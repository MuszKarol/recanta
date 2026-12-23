package io.github.muszkarol.recanta.grants.application.port.out;

import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface GrantRepository {

    void save(Grant grant);

    Optional<Grant> find(String tenantId, String grantId);

    List<Grant> findByAgent(String tenantId, String agentId);

    List<Grant> list(String tenantId, @Nullable GrantStatus status, int limit);

    /** Grants past their expiry that are not yet REVOKED or EXPIRED, oldest first, across tenants. */
    List<Grant> expired(Instant now, int limit);
}
