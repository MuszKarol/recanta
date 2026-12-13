package io.github.muszkarol.recanta.ingestion.upload;

import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcUploadStore implements UploadStore {

    private final JdbcClient jdbc;

    JdbcUploadStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(Upload u) {
        jdbc.sql("""
                INSERT INTO upload (version_id, tenant_id, space_id, document_id, number, title, filename,
                    content_type, size_bytes, sha256, raw_uri, text_uri, language, status, error, uploaded_by,
                    uploaded_at)
                VALUES (:version, :tenant, :space, :doc, :number, :title, :filename, :type, :size, :sha, :raw,
                    :text, :lang, :status, :error, :by, :at)
                ON CONFLICT (version_id) DO UPDATE SET text_uri = EXCLUDED.text_uri, language = EXCLUDED.language,
                    status = EXCLUDED.status, error = EXCLUDED.error
                """)
                .param("version", u.versionId()).param("tenant", u.tenantId()).param("space", u.spaceId())
                .param("doc", u.documentId()).param("number", u.number()).param("title", u.title())
                .param("filename", u.filename()).param("type", u.contentType()).param("size", u.sizeBytes())
                .param("sha", u.sha256()).param("raw", u.rawUri().toString())
                .param("text", u.textUri() == null ? null : u.textUri().toString())
                .param("lang", u.language()).param("status", u.status().name()).param("error", u.error())
                .param("by", u.uploadedBy()).param("at", Timestamp.from(u.uploadedAt()))
                .update();
    }

    @Override
    public Optional<Upload> find(String tenantId, String versionId) {
        return jdbc.sql("SELECT * FROM upload WHERE tenant_id = :tenant AND version_id = :version")
                .param("tenant", tenantId).param("version", versionId)
                .query(JdbcUploadStore::map).optional();
    }

    @Override
    public Optional<Upload> latest(String tenantId, String documentId) {
        return jdbc.sql("""
                SELECT * FROM upload WHERE tenant_id = :tenant AND document_id = :doc ORDER BY number DESC LIMIT 1
                """)
                .param("tenant", tenantId).param("doc", documentId)
                .query(JdbcUploadStore::map).optional();
    }

    private static Upload map(ResultSet rs, int row) throws SQLException {
        String text = rs.getString("text_uri");
        return new Upload(rs.getString("version_id"), rs.getString("tenant_id"), rs.getString("space_id"),
                rs.getString("document_id"), rs.getInt("number"), rs.getString("title"), rs.getString("filename"),
                rs.getString("content_type"), rs.getLong("size_bytes"), rs.getString("sha256"),
                URI.create(rs.getString("raw_uri")), text == null ? null : URI.create(text),
                rs.getString("language"), UploadStatus.valueOf(rs.getString("status")), rs.getString("error"),
                rs.getString("uploaded_by"), rs.getTimestamp("uploaded_at").toInstant());
    }
}
