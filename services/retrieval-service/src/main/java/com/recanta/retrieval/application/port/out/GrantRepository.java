package com.recanta.retrieval.application.port.out;

import com.recanta.retrieval.domain.Grant;
import java.util.List;
import java.util.Optional;

public interface GrantRepository {

    void save(Grant grant);

    Optional<Grant> findGrant(String tenantId, String grantId);

    List<Grant> findByAgent(String tenantId, String agentId);
}
