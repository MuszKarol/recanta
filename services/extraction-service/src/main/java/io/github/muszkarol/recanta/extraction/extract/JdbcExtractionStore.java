package io.github.muszkarol.recanta.extraction.extract;

import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcExtractionStore implements ExtractionStore {

    private final JdbcClient jdbc;

    JdbcExtractionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Extraction> find(String tenantId, String versionId) {
        return jdbc.sql("SELECT * FROM extraction WHERE tenant_id = ? AND version_id = ?")
                .params(tenantId, versionId)
                .query(JdbcExtractionStore::map)
                .optional();
    }

    @Override
    public void save(Extraction e) {
        jdbc.sql("""
                INSERT INTO extraction (tenant_id, version_id, document_id, space_id, status, text_uri, language,
                    characters, ocr, pages, tables, failure, finished_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (tenant_id, version_id) DO NOTHING
                """)
                .params(e.tenantId(), e.versionId(), e.documentId(), e.spaceId(), e.status().name(),
                        e.textUri() == null ? null : e.textUri().toString(), e.language(), e.characters(), e.ocr(),
                        e.pages(), e.tables(), e.failure() == null ? null : e.failure().name(),
                        Timestamp.from(e.finishedAt()))
                .update();
    }

    private static Extraction map(ResultSet rs, int row) throws SQLException {
        String text = rs.getString("text_uri");
        String failure = rs.getString("failure");
        int pageCount = rs.getInt("pages");
        Integer pages = rs.wasNull() ? null : pageCount;
        return new Extraction(rs.getString("tenant_id"), rs.getString("version_id"), rs.getString("document_id"),
                rs.getString("space_id"), Extraction.Status.valueOf(rs.getString("status")),
                text == null ? null : URI.create(text), rs.getString("language"), rs.getInt("characters"),
                rs.getBoolean("ocr"), pages, rs.getInt("tables"),
                failure == null ? null : FailureReason.valueOf(failure),
                rs.getTimestamp("finished_at").toInstant());
    }
}
