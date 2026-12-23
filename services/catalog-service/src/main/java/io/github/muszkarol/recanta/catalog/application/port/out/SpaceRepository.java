package io.github.muszkarol.recanta.catalog.application.port.out;

import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SpaceRepository {

    void save(KnowledgeSpace space);

    Optional<KnowledgeSpace> findSpace(String tenantId, String spaceId);

    List<KnowledgeSpace> findAll(String tenantId, Collection<String> spaceIds);
}
