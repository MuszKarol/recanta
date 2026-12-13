package io.github.muszkarol.recanta.cleaning.clean;

import java.net.URI;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCleaningStore implements CleaningStore {

    private final JdbcClient jdbc;

    JdbcCleaningStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CleanedVersion> find(String tenantId, String versionId) {
        return jdbc.sql("SELECT * FROM cleaned_version WHERE tenant_id = ? AND version_id = ?")
                .params(tenantId, versionId)
                .query(JdbcCleaningStore::map)
                .optional();
    }

    @Override
    public void save(CleanedVersion v) {
        Long h = v.simHash();
        jdbc.sql("""
                INSERT INTO cleaned_version (tenant_id, version_id, document_id, space_id, clean_uri, sha256, sim_hash,
                    band0, band1, band2, band3, quality_score, issues, duplicate_of, exact_duplicate, cleaned_at)
                VALUES (:tenant, :version, :document, :space, :uri, :sha, :hash, :b0, :b1, :b2, :b3, :score,
                    string_to_array(:issues, ','), :duplicateOf, :exact, :at)
                ON CONFLICT (tenant_id, version_id) DO NOTHING
                """)
                .params(Map.ofEntries(
                        Map.entry("tenant", v.tenantId()), Map.entry("version", v.versionId()),
                        Map.entry("document", v.documentId()), Map.entry("space", v.spaceId()),
                        Map.entry("uri", v.cleanUri().toString()), Map.entry("sha", v.sha256()),
                        Map.entry("score", v.qualityScore()),
                        Map.entry("issues", v.issues().stream().map(Enum::name).sorted().collect(Collectors.joining(","))),
                        Map.entry("exact", v.exactDuplicate()), Map.entry("at", Timestamp.from(v.cleanedAt()))))
                .param("hash", h)
                .param("b0", h == null ? null : SimHash.band(h, 0))
                .param("b1", h == null ? null : SimHash.band(h, 1))
                .param("b2", h == null ? null : SimHash.band(h, 2))
                .param("b3", h == null ? null : SimHash.band(h, 3))
                .param("duplicateOf", v.duplicateOf())
                .update();
    }

    @Override
    public Optional<String> firstWithHash(String tenantId, String sha256, String excludeDocumentId) {
        return jdbc.sql("""
                SELECT version_id FROM cleaned_version
                WHERE tenant_id = ? AND sha256 = ? AND document_id <> ?
                ORDER BY cleaned_at, version_id LIMIT 1
                """)
                .params(tenantId, sha256, excludeDocumentId)
                .query(String.class)
                .optional();
    }

    @Override
    public List<Candidate> sharingBand(String tenantId, long simHash, String excludeDocumentId, int limit) {
        return jdbc.sql("""
                SELECT version_id, sim_hash FROM cleaned_version
                WHERE tenant_id = ? AND document_id <> ?
                  AND (band0 = ? OR band1 = ? OR band2 = ? OR band3 = ?)
                ORDER BY cleaned_at, version_id LIMIT ?
                """)
                .params(tenantId, excludeDocumentId, SimHash.band(simHash, 0), SimHash.band(simHash, 1),
                        SimHash.band(simHash, 2), SimHash.band(simHash, 3), limit)
                .query((rs, row) -> new Candidate(rs.getString("version_id"), rs.getLong("sim_hash")))
                .list();
    }

    private static CleanedVersion map(ResultSet rs, int row) throws SQLException {
        long hash = rs.getLong("sim_hash");
        Long simHash = rs.wasNull() ? null : hash;
        Array issues = rs.getArray("issues");
        Set<QualityIssue> parsed = EnumSet.noneOf(QualityIssue.class);
        Arrays.stream((String[]) issues.getArray()).map(QualityIssue::valueOf).forEach(parsed::add);
        return new CleanedVersion(rs.getString("tenant_id"), rs.getString("version_id"), rs.getString("document_id"),
                rs.getString("space_id"), URI.create(rs.getString("clean_uri")), rs.getString("sha256"), simHash,
                rs.getInt("quality_score"), parsed, rs.getString("duplicate_of"), rs.getBoolean("exact_duplicate"),
                rs.getTimestamp("cleaned_at").toInstant());
    }
}
