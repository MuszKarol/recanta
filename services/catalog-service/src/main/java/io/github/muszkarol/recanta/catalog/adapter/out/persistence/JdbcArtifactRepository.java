package io.github.muszkarol.recanta.catalog.adapter.out.persistence;

import io.github.muszkarol.recanta.catalog.application.port.out.ArtifactRepository;
import io.github.muszkarol.recanta.catalog.domain.ArtifactType;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcArtifactRepository implements ArtifactRepository {

    private final JdbcClient jdbc;

    JdbcArtifactRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(String tenantId, String versionId, ArtifactType type, String uri) {
        jdbc.sql("""
                INSERT INTO version_artifact (tenant_id, version_id, type, uri) VALUES (:tenant, :version, :type, :uri)
                ON CONFLICT (version_id, type) DO UPDATE SET uri = EXCLUDED.uri
                """)
                .param("tenant", tenantId).param("version", versionId).param("type", type.name()).param("uri", uri)
                .update();
    }

    @Override
    public Optional<String> find(String tenantId, String versionId, ArtifactType type) {
        return jdbc.sql("""
                SELECT uri FROM version_artifact WHERE tenant_id = :tenant AND version_id = :version AND type = :type
                """)
                .param("tenant", tenantId).param("version", versionId).param("type", type.name())
                .query(String.class).optional();
    }
}
