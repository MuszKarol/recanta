package io.github.muszkarol.recanta.steward.text;

import java.net.URI;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcVersionTexts implements VersionTexts {

    private final JdbcClient jdbc;

    JdbcVersionTexts(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void remember(String tenantId, String versionId, String documentId, URI text) {
        jdbc.sql("""
                INSERT INTO version_text (tenant_id, version_id, document_id, text_uri) VALUES (?, ?, ?, ?)
                ON CONFLICT (tenant_id, version_id) DO UPDATE SET text_uri = EXCLUDED.text_uri
                """)
                .params(tenantId, versionId, documentId, text.toString())
                .update();
    }

    @Override
    public Optional<URI> find(String tenantId, String versionId) {
        return jdbc.sql("SELECT text_uri FROM version_text WHERE tenant_id = ? AND version_id = ?")
                .params(tenantId, versionId)
                .query(String.class)
                .optional()
                .map(URI::create);
    }
}
