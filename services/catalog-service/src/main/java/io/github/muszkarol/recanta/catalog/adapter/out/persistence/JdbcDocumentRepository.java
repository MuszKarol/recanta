package io.github.muszkarol.recanta.catalog.adapter.out.persistence;

import io.github.muszkarol.recanta.catalog.application.port.out.DocumentRepository;
import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.VersionCleaning;
import io.github.muszkarol.recanta.catalog.domain.VersionScreening;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.context.Classification;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcDocumentRepository implements DocumentRepository {

    private final JdbcClient jdbc;

    JdbcDocumentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Document d) {
        jdbc.sql("""
                INSERT INTO document (id, tenant_id, space_id, title, source, tags, active_version_id, created_at)
                VALUES (:id, :tenant, :space, :title, :source, string_to_array(:tags, chr(31)), :active, :createdAt)
                ON CONFLICT (id) DO UPDATE SET title = EXCLUDED.title, tags = EXCLUDED.tags,
                    active_version_id = EXCLUDED.active_version_id
                """)
                .param("id", d.id()).param("tenant", d.tenantId()).param("space", d.spaceId())
                .param("title", d.title()).param("source", d.source())
                .param("tags", String.join("\u001f", d.tags())).param("active", d.activeVersionId())
                .param("createdAt", Timestamp.from(d.createdAt()))
                .update();
    }

    @Override
    public Optional<Document> findDocument(String tenantId, String documentId) {
        return jdbc.sql("SELECT * FROM document WHERE tenant_id = :tenant AND id = :id")
                .param("tenant", tenantId).param("id", documentId)
                .query(JdbcDocumentRepository::mapDocument).optional();
    }

    @Override
    public List<Document> findBySpace(String tenantId, String spaceId, int limit, int offset) {
        return jdbc.sql("""
                SELECT * FROM document WHERE tenant_id = :tenant AND space_id = :space
                ORDER BY created_at DESC LIMIT :limit OFFSET :offset
                """)
                .param("tenant", tenantId).param("space", spaceId).param("limit", limit).param("offset", offset)
                .query(JdbcDocumentRepository::mapDocument).list();
    }

    @Override
    public void saveVersion(DocumentVersion v) {
        jdbc.sql("""
                INSERT INTO document_version (id, tenant_id, document_id, number, sha256, status, classification,
                    created_by, created_at, updated_at, recall_id, replacement_version_id)
                VALUES (:id, :tenant, :doc, :number, :sha, :status, :cls, :by, :createdAt, :updatedAt, :recall,
                    :replacement)
                ON CONFLICT (id) DO UPDATE SET status = EXCLUDED.status, classification = EXCLUDED.classification,
                    updated_at = EXCLUDED.updated_at, recall_id = EXCLUDED.recall_id,
                    replacement_version_id = EXCLUDED.replacement_version_id
                """)
                .param("id", v.id()).param("tenant", v.tenantId()).param("doc", v.documentId())
                .param("number", v.number()).param("sha", v.sha256()).param("status", v.status().name())
                .param("cls", v.classification().level()).param("by", v.createdBy())
                .param("createdAt", Timestamp.from(v.createdAt())).param("updatedAt", Timestamp.from(v.updatedAt()))
                .param("recall", v.recallId()).param("replacement", v.replacementVersionId())
                .update();
    }

    @Override
    public Optional<DocumentVersion> findVersion(String tenantId, String versionId) {
        return jdbc.sql("SELECT * FROM document_version WHERE tenant_id = :tenant AND id = :id")
                .param("tenant", tenantId).param("id", versionId)
                .query(JdbcDocumentRepository::mapVersion).optional();
    }

    @Override
    public List<DocumentVersion> findVersions(String tenantId, String documentId) {
        return jdbc.sql("SELECT * FROM document_version WHERE tenant_id = :tenant AND document_id = :doc ORDER BY number")
                .param("tenant", tenantId).param("doc", documentId)
                .query(JdbcDocumentRepository::mapVersion).list();
    }

    @Override
    public List<DocumentVersion> findVersions(String tenantId, Collection<String> versionIds) {
        if (versionIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT * FROM document_version WHERE tenant_id = :tenant AND id IN (:ids) ORDER BY id")
                .param("tenant", tenantId).param("ids", versionIds)
                .query(JdbcDocumentRepository::mapVersion).list();
    }

    @Override
    public void saveCleaning(VersionCleaning c) {
        jdbc.sql("""
                INSERT INTO version_cleaning (version_id, tenant_id, quality_score, quality_issues, duplicate_of,
                    exact_duplicate, cleaned_at)
                VALUES (:version, :tenant, :score, :issues, :duplicateOf, :exact, :at)
                ON CONFLICT (version_id) DO UPDATE SET quality_score = EXCLUDED.quality_score,
                    quality_issues = EXCLUDED.quality_issues, duplicate_of = EXCLUDED.duplicate_of,
                    exact_duplicate = EXCLUDED.exact_duplicate, cleaned_at = EXCLUDED.cleaned_at
                """)
                .param("version", c.versionId()).param("tenant", c.tenantId()).param("score", c.qualityScore())
                .param("issues", c.qualityIssues().toArray(String[]::new)).param("duplicateOf", c.duplicateOf())
                .param("exact", c.exactDuplicate()).param("at", Timestamp.from(c.cleanedAt()))
                .update();
    }

    @Override
    public Optional<VersionCleaning> findCleaning(String tenantId, String versionId) {
        return findCleanings(tenantId, List.of(versionId)).stream().findFirst();
    }

    @Override
    public List<VersionCleaning> findCleanings(String tenantId, Collection<String> versionIds) {
        if (versionIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT * FROM version_cleaning WHERE tenant_id = :tenant AND version_id IN (:ids)")
                .param("tenant", tenantId).param("ids", versionIds)
                .query((rs, row) -> new VersionCleaning(rs.getString("tenant_id"), rs.getString("version_id"),
                        rs.getInt("quality_score"), Arrays.asList((String[]) rs.getArray("quality_issues").getArray()),
                        rs.getString("duplicate_of"), rs.getBoolean("exact_duplicate"),
                        rs.getTimestamp("cleaned_at").toInstant()))
                .list();
    }

    @Override
    public void saveScreening(VersionScreening s) {
        List<String> types = List.copyOf(new TreeMap<>(s.residualPii()).keySet());
        jdbc.sql("""
                INSERT INTO version_screening (version_id, tenant_id, screened, note, residual_types, residual_counts,
                    summary, keywords, language, suggested_classification, screened_at)
                VALUES (:version, :tenant, :screened, :note, :types, :counts, :summary, :keywords, :language,
                    :suggested, :at)
                ON CONFLICT (version_id) DO UPDATE SET screened = EXCLUDED.screened, note = EXCLUDED.note,
                    residual_types = EXCLUDED.residual_types, residual_counts = EXCLUDED.residual_counts,
                    summary = EXCLUDED.summary, keywords = EXCLUDED.keywords, language = EXCLUDED.language,
                    suggested_classification = EXCLUDED.suggested_classification, screened_at = EXCLUDED.screened_at
                """)
                .param("version", s.versionId()).param("tenant", s.tenantId()).param("screened", s.screened())
                .param("note", s.note()).param("types", types.toArray(String[]::new))
                .param("counts", types.stream().map(s.residualPii()::get).toArray(Integer[]::new))
                .param("summary", s.summary()).param("keywords", s.keywords().toArray(String[]::new))
                .param("language", s.language())
                .param("suggested", s.suggestedClassification() == null ? null : s.suggestedClassification().level())
                .param("at", Timestamp.from(s.screenedAt()))
                .update();
    }

    @Override
    public List<VersionScreening> findScreenings(String tenantId, Collection<String> versionIds) {
        if (versionIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT * FROM version_screening WHERE tenant_id = :tenant AND version_id IN (:ids)")
                .param("tenant", tenantId).param("ids", versionIds)
                .query(JdbcDocumentRepository::mapScreening).list();
    }

    private static VersionScreening mapScreening(ResultSet rs, int row) throws SQLException {
        String[] types = (String[]) rs.getArray("residual_types").getArray();
        Integer[] counts = (Integer[]) rs.getArray("residual_counts").getArray();
        Map<String, Integer> residual = new TreeMap<>();
        for (int i = 0; i < types.length; i++) {
            residual.put(types[i], counts[i]);
        }
        int suggested = rs.getInt("suggested_classification");
        return new VersionScreening(rs.getString("tenant_id"), rs.getString("version_id"),
                rs.getBoolean("screened"), rs.getString("note"), residual, rs.getString("summary"),
                Arrays.asList((String[]) rs.getArray("keywords").getArray()), rs.getString("language"),
                rs.wasNull() ? null : Classification.ofLevel(suggested), rs.getTimestamp("screened_at").toInstant());
    }

    private static Document mapDocument(ResultSet rs, int row) throws SQLException {
        Array tags = rs.getArray("tags");
        return new Document(rs.getString("id"), rs.getString("tenant_id"), rs.getString("space_id"),
                rs.getString("title"), rs.getString("source"),
                tags == null ? List.of() : Arrays.asList((String[]) tags.getArray()),
                rs.getString("active_version_id"), rs.getTimestamp("created_at").toInstant());
    }

    private static DocumentVersion mapVersion(ResultSet rs, int row) throws SQLException {
        return new DocumentVersion(rs.getString("id"), rs.getString("tenant_id"), rs.getString("document_id"),
                rs.getInt("number"), rs.getString("sha256"), VersionStatus.valueOf(rs.getString("status")),
                Classification.ofLevel(rs.getInt("classification")), rs.getString("created_by"),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(),
                rs.getString("recall_id"), rs.getString("replacement_version_id"));
    }
}
