package io.github.muszkarol.recanta.lineage.graph;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public class JdbcGraphStore implements GraphReader, GraphWriter {

    private static final TypeReference<List<Recipient>> RECIPIENTS = new TypeReference<>() {};
    private static final TypeReference<List<Delivery>> DELIVERIES = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public JdbcGraphStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void putVersionChunks(String tenantId, String spaceId, String documentId, String versionId,
            List<String> chunkIds, Map<String, List<String>> subjectTokensByChunk) {
        if (!chunkIds.isEmpty()) {
            jdbc.sql("""
                    INSERT INTO version_chunk (tenant_id, chunk_id, space_id, document_id, version_id)
                    SELECT :tenant, chunk, :space, :document, :version FROM unnest(CAST(:chunks AS text[])) AS chunk
                    ON CONFLICT DO NOTHING
                    """)
                    .param("tenant", tenantId).param("space", spaceId).param("document", documentId)
                    .param("version", versionId).param("chunks", chunkIds.toArray(String[]::new)).update();
        }
        List<String> chunks = new ArrayList<>();
        List<String> tokens = new ArrayList<>();
        subjectTokensByChunk.forEach((chunkId, chunkTokens) -> chunkTokens.forEach(token -> {
            chunks.add(chunkId);
            tokens.add(token);
        }));
        if (!chunks.isEmpty()) {
            jdbc.sql("""
                    INSERT INTO chunk_subject (tenant_id, chunk_id, subject_token)
                    SELECT :tenant, chunk, token FROM unnest(CAST(:chunks AS text[]), CAST(:tokens AS text[]))
                        AS t (chunk, token)
                    ON CONFLICT DO NOTHING
                    """)
                    .param("tenant", tenantId).param("chunks", chunks.toArray(String[]::new))
                    .param("tokens", tokens.toArray(String[]::new)).update();
        }
    }

    @Override
    public void putDataCategories(String tenantId, String versionId, Collection<String> categories) {
        if (categories.isEmpty()) {
            return;
        }
        jdbc.sql("""
                INSERT INTO version_data_category (tenant_id, version_id, category)
                SELECT :tenant, :version, category FROM unnest(CAST(:categories AS text[])) AS category
                ON CONFLICT DO NOTHING
                """)
                .param("tenant", tenantId).param("version", versionId)
                .param("categories", categories.toArray(String[]::new)).update();
    }

    @Override
    public void putUsages(String tenantId, List<UsageEdge> usages) {
        if (usages.isEmpty()) {
            return;
        }
        jdbc.sql("""
                INSERT INTO chunk_usage (tenant_id, request_id, chunk_id, agent_id, subject_id, occurred_at)
                SELECT :tenant, request, chunk, agent, subject, at
                FROM unnest(CAST(:requests AS text[]), CAST(:chunks AS text[]), CAST(:agents AS text[]),
                            CAST(:subjects AS text[]), CAST(:at AS timestamptz[]))
                    AS u (request, chunk, agent, subject, at)
                ON CONFLICT DO NOTHING
                """)
                .param("tenant", tenantId)
                .param("requests", usages.stream().map(UsageEdge::requestId).toArray(String[]::new))
                .param("chunks", usages.stream().map(UsageEdge::chunkId).toArray(String[]::new))
                .param("agents", usages.stream().map(UsageEdge::agentId).toArray(String[]::new))
                .param("subjects", usages.stream().map(UsageEdge::subjectId).toArray(String[]::new))
                .param("at", usages.stream().map(u -> u.occurredAt().toString()).toArray(String[]::new))
                .update();
    }

    @Override
    public void putAnswer(String tenantId, AnswerNode a) {
        jdbc.sql("""
                INSERT INTO answer_node (answer_id, tenant_id, agent_id, subject_id, reported_at, request_ids,
                    cited_chunk_ids, recipients, deliveries)
                VALUES (:id, :tenant, :agent, :subject, :at, :requests, :cited, CAST(:recipients AS JSONB),
                    CAST(:deliveries AS JSONB))
                ON CONFLICT (answer_id) DO UPDATE SET recipients = EXCLUDED.recipients,
                    deliveries = EXCLUDED.deliveries
                WHERE answer_node.tenant_id = EXCLUDED.tenant_id
                """)
                .param("id", a.answerId()).param("tenant", tenantId).param("agent", a.agentId())
                .param("subject", a.subjectId()).param("at", Timestamp.from(a.reportedAt()))
                .param("requests", a.requestIds().toArray(String[]::new))
                .param("cited", a.citedChunkIds().toArray(String[]::new))
                .param("recipients", json.writeValueAsString(a.recipients()))
                .param("deliveries", json.writeValueAsString(a.deliveries())).update();
    }

    @Override
    public void putDerivation(String tenantId, Derivation d) {
        jdbc.sql("""
                INSERT INTO answer_derivation (tenant_id, answer_id, space_id, document_id, version_id, detected_at)
                VALUES (:tenant, :answer, :space, :document, :version, :at) ON CONFLICT DO NOTHING
                """)
                .param("tenant", tenantId).param("answer", d.answerId()).param("space", d.spaceId())
                .param("document", d.documentId()).param("version", d.versionId())
                .param("at", Timestamp.from(d.detectedAt())).update();
    }

    @Override
    public List<ChunkRef> chunks(String tenantId, Collection<String> versionIds, Collection<String> documentIds,
            Collection<String> spaceIds) {
        return jdbc.sql("""
                SELECT space_id, document_id, version_id, chunk_id FROM version_chunk
                WHERE tenant_id = :tenant
                  AND (version_id = ANY(:versions) OR document_id = ANY(:documents) OR space_id = ANY(:spaces))
                ORDER BY version_id, chunk_id
                """)
                .param("tenant", tenantId).param("versions", array(versionIds))
                .param("documents", array(documentIds)).param("spaces", array(spaceIds))
                .query((rs, n) -> new ChunkRef(rs.getString("space_id"), rs.getString("document_id"),
                        rs.getString("version_id"), rs.getString("chunk_id")))
                .list();
    }

    @Override
    public List<UsageEdge> usages(String tenantId, Collection<String> chunkIds, Instant from, Instant to) {
        return jdbc.sql("""
                SELECT request_id, chunk_id, agent_id, subject_id, occurred_at FROM chunk_usage
                WHERE tenant_id = :tenant AND chunk_id = ANY(:chunks) AND occurred_at BETWEEN :from AND :to
                """)
                .param("tenant", tenantId).param("chunks", array(chunkIds))
                .param("from", Timestamp.from(from)).param("to", Timestamp.from(to))
                .query((rs, n) -> new UsageEdge(rs.getString("request_id"), rs.getString("chunk_id"),
                        rs.getString("agent_id"), rs.getString("subject_id"),
                        rs.getTimestamp("occurred_at").toInstant()))
                .list();
    }

    @Override
    public List<AnswerNode> answersForRequests(String tenantId, Collection<String> requestIds) {
        if (requestIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT * FROM answer_node WHERE tenant_id = :tenant AND request_ids && CAST(:requests AS text[])
                """)
                .param("tenant", tenantId).param("requests", array(requestIds))
                .query(this::answer).list();
    }

    @Override
    public List<Derivation> derivations(String tenantId, Collection<String> answerIds) {
        if (answerIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT answer_id, space_id, document_id, version_id, detected_at FROM answer_derivation
                WHERE tenant_id = :tenant AND answer_id = ANY(:answers) ORDER BY version_id
                """)
                .param("tenant", tenantId).param("answers", array(answerIds))
                .query((rs, n) -> new Derivation(rs.getString("answer_id"), rs.getString("space_id"),
                        rs.getString("document_id"), rs.getString("version_id"),
                        rs.getTimestamp("detected_at").toInstant()))
                .list();
    }

    @Override
    public Set<String> dataSubjects(String tenantId, Collection<String> chunkIds) {
        return new HashSet<>(jdbc.sql("""
                SELECT DISTINCT subject_token FROM chunk_subject WHERE tenant_id = :tenant AND chunk_id = ANY(:chunks)
                """).param("tenant", tenantId).param("chunks", array(chunkIds)).query(String.class).list());
    }

    @Override
    public Set<String> dataCategories(String tenantId, Collection<String> versionIds) {
        return new HashSet<>(jdbc.sql("""
                SELECT DISTINCT category FROM version_data_category
                WHERE tenant_id = :tenant AND version_id = ANY(:versions)
                """).param("tenant", tenantId).param("versions", array(versionIds)).query(String.class).list());
    }

    private AnswerNode answer(ResultSet rs, int row) throws SQLException {
        return new AnswerNode(rs.getString("answer_id"), rs.getString("agent_id"), rs.getString("subject_id"),
                rs.getTimestamp("reported_at").toInstant(), strings(rs.getArray("request_ids")),
                strings(rs.getArray("cited_chunk_ids")), json.readValue(rs.getString("recipients"), RECIPIENTS),
                json.readValue(rs.getString("deliveries"), DELIVERIES));
    }

    static List<String> strings(Array array) throws SQLException {
        return Arrays.asList((String[]) array.getArray());
    }

    private static String[] array(Collection<String> values) {
        return values.toArray(String[]::new);
    }
}
