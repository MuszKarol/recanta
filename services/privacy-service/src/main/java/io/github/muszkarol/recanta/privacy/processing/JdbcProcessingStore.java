package io.github.muszkarol.recanta.privacy.processing;

import io.github.muszkarol.recanta.privacy.detection.InjectionDetector.Suspicion;
import java.sql.Timestamp;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcProcessingStore implements ProcessingStore {

    private final JdbcClient jdbc;

    JdbcProcessingStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isProcessed(String tenantId, String versionId) {
        return jdbc.sql("SELECT count(*) FROM pii_processing WHERE tenant_id = :tenant AND version_id = :version")
                .param("tenant", tenantId).param("version", versionId)
                .query(Integer.class).single() > 0;
    }

    @Override
    public void save(ProcessingResult r) {
        jdbc.sql("""
                INSERT INTO pii_processing (version_id, tenant_id, document_id, anonymized_uri, data_subjects,
                    suspicious_count, processed_at)
                VALUES (:version, :tenant, :doc, :uri, :subjects, :suspicious, :at)
                """)
                .param("version", r.versionId()).param("tenant", r.tenantId()).param("doc", r.documentId())
                .param("uri", r.anonymizedUri().toString()).param("subjects", r.dataSubjects())
                .param("suspicious", r.suspicions().size()).param("at", Timestamp.from(r.processedAt()))
                .update();
        for (AppliedFinding f : r.findings()) {
            jdbc.sql("""
                    INSERT INTO pii_finding (tenant_id, version_id, entity_type, start_offset, end_offset,
                        confidence, action, token)
                    VALUES (:tenant, :version, :type, :start, :end, :confidence, :action, :token)
                    """)
                    .param("tenant", r.tenantId()).param("version", r.versionId()).param("type", f.type().name())
                    .param("start", f.start()).param("end", f.end()).param("confidence", (float) f.confidence())
                    .param("action", f.action()).param("token", f.token())
                    .update();
        }
        for (Suspicion s : r.suspicions()) {
            jdbc.sql("""
                    INSERT INTO suspicious_fragment (version_id, start_offset, end_offset, fragment)
                    VALUES (:version, :start, :end, :fragment)
                    """)
                    .param("version", r.versionId()).param("start", s.start()).param("end", s.end())
                    .param("fragment", s.fragment())
                    .update();
        }
    }
}
