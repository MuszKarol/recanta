package com.recanta.catalog.application.port.out;

import com.recanta.catalog.domain.KnowledgeSpace;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SpaceRepository {

    void save(KnowledgeSpace space);

    Optional<KnowledgeSpace> findSpace(String tenantId, String spaceId);

    List<KnowledgeSpace> findAll(String tenantId, Collection<String> spaceIds);
}
