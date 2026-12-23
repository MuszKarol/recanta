package io.github.muszkarol.recanta.indexing.index;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** pgvector adapter of the chunk index; a Qdrant adapter replaces it in phase 2. */
@Repository
class JdbcChunkIndex implements ChunkIndex {

    private final JdbcClient jdbc;

    JdbcChunkIndex(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void upsert(List<IndexedChunk> chunks) {
        for (IndexedChunk c : chunks) {
            jdbc.sql("""
                    INSERT INTO chunk_vector (chunk_id, tenant_id, space_id, document_id, version_id, position,
                        classification, status, anonymization, embedding_model, lang, title, content, token_count,
                        embedding, indexed_at)
                    VALUES (:chunk, :tenant, :space, :doc, :version, :position, :cls, :status, :anon, :model, :lang,
                        :title, :content, :tokens, CAST(:embedding AS vector), :at)
                    ON CONFLICT (chunk_id) DO UPDATE SET content = EXCLUDED.content, embedding = EXCLUDED.embedding,
                        classification = EXCLUDED.classification, embedding_model = EXCLUDED.embedding_model,
                        indexed_at = EXCLUDED.indexed_at
                    """)
                    .param("chunk", c.chunkId()).param("tenant", c.tenantId()).param("space", c.spaceId())
                    .param("doc", c.documentId()).param("version", c.versionId()).param("position", c.position())
                    .param("cls", c.classification()).param("status", c.status().name())
                    .param("anon", c.anonymization()).param("model", c.embeddingModel()).param("lang", c.lang())
                    .param("title", c.title()).param("content", c.content()).param("tokens", c.tokenCount())
                    .param("embedding", vectorLiteral(c.embedding())).param("at", Timestamp.from(c.indexedAt()))
                    .update();
        }
    }

    @Override
    public int countForVersion(String tenantId, String versionId) {
        return jdbc.sql("SELECT count(*) FROM chunk_vector WHERE tenant_id = :tenant AND version_id = :version")
                .param("tenant", tenantId).param("version", versionId)
                .query(Integer.class).single();
    }

    @Override
    public int setStatusForVersions(String tenantId, Collection<String> versionIds, PointStatus status) {
        if (versionIds.isEmpty()) {
            return 0;
        }
        return jdbc.sql("""
                UPDATE chunk_vector SET status = :status
                WHERE tenant_id = :tenant AND version_id IN (:ids) AND status <> 'RECALLED'
                """)
                .param("status", status.name()).param("tenant", tenantId).param("ids", versionIds)
                .update();
    }

    @Override
    public int setStatusForChunks(String tenantId, Collection<String> chunkIds, PointStatus status) {
        if (chunkIds.isEmpty()) {
            return 0;
        }
        return jdbc.sql("""
                UPDATE chunk_vector SET status = :status
                WHERE tenant_id = :tenant AND chunk_id IN (:ids) AND status <> 'RECALLED'
                """)
                .param("status", status.name()).param("tenant", tenantId).param("ids", chunkIds)
                .update();
    }

    static String vectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}
