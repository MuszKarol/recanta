package io.github.muszkarol.recanta.catalog.adapter.out.persistence;

import io.github.muszkarol.recanta.catalog.application.port.out.SpaceRepository;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewPolicy;
import io.github.muszkarol.recanta.commons.context.Classification;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSpaceRepository implements SpaceRepository {

    private final JdbcClient jdbc;

    JdbcSpaceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(KnowledgeSpace s) {
        jdbc.sql("""
                INSERT INTO knowledge_space (id, tenant_id, name, owner_id, default_classification,
                    anonymization_profile, chunking_strategy, embedding_model, retention_days, review_required,
                    auto_approve_max, frozen, created_at)
                VALUES (:id, :tenant, :name, :owner, :cls, :anon, :chunking, :model, :retention, :review,
                    :autoMax, :frozen, :createdAt)
                ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, default_classification = EXCLUDED.default_classification,
                    anonymization_profile = EXCLUDED.anonymization_profile, chunking_strategy = EXCLUDED.chunking_strategy,
                    embedding_model = EXCLUDED.embedding_model, retention_days = EXCLUDED.retention_days,
                    review_required = EXCLUDED.review_required, auto_approve_max = EXCLUDED.auto_approve_max,
                    frozen = EXCLUDED.frozen
                """)
                .param("id", s.id()).param("tenant", s.tenantId()).param("name", s.name())
                .param("owner", s.ownerId()).param("cls", s.defaultClassification().level())
                .param("anon", s.anonymizationProfile()).param("chunking", s.chunkingStrategy())
                .param("model", s.embeddingModel()).param("retention", s.retentionDays())
                .param("review", s.reviewPolicy().reviewRequired())
                .param("autoMax", s.reviewPolicy().autoApproveMax().level())
                .param("frozen", s.frozen()).param("createdAt", Timestamp.from(s.createdAt()))
                .update();
    }

    @Override
    public Optional<KnowledgeSpace> findSpace(String tenantId, String spaceId) {
        return jdbc.sql("SELECT * FROM knowledge_space WHERE tenant_id = :tenant AND id = :id")
                .param("tenant", tenantId).param("id", spaceId)
                .query(JdbcSpaceRepository::map).optional();
    }

    @Override
    public List<KnowledgeSpace> findAll(String tenantId, Collection<String> spaceIds) {
        if (spaceIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT * FROM knowledge_space WHERE tenant_id = :tenant AND id IN (:ids) ORDER BY name")
                .param("tenant", tenantId).param("ids", spaceIds)
                .query(JdbcSpaceRepository::map).list();
    }

    private static KnowledgeSpace map(ResultSet rs, int row) throws SQLException {
        return new KnowledgeSpace(rs.getString("id"), rs.getString("tenant_id"), rs.getString("name"),
                rs.getString("owner_id"), Classification.ofLevel(rs.getInt("default_classification")),
                rs.getString("anonymization_profile"), rs.getString("chunking_strategy"),
                rs.getString("embedding_model"), rs.getInt("retention_days"),
                new ReviewPolicy(rs.getBoolean("review_required"),
                        Classification.ofLevel(rs.getInt("auto_approve_max"))),
                rs.getBoolean("frozen"), rs.getTimestamp("created_at").toInstant());
    }
}
