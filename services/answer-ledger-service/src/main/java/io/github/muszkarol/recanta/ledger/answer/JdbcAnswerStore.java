package io.github.muszkarol.recanta.ledger.answer;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcAnswerStore implements AnswerStore {

    private final JdbcClient jdbc;

    public JdbcAnswerStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Answer a) {
        jdbc.sql("""
                INSERT INTO answer (answer_id, tenant_id, subject_id, agent_id, answer_hash, request_ids,
                    cited_chunk_ids, citation_outside_retrieval, receipt, reported_at)
                VALUES (:id, :tenant, :subject, :agent, :hash, :requests, :cited, :outside, :receipt, :at)
                """)
                .param("id", a.answerId()).param("tenant", a.tenantId()).param("subject", a.subjectId())
                .param("agent", a.agentId()).param("hash", a.answerHash())
                .param("requests", a.requestIds().toArray(String[]::new))
                .param("cited", a.citedChunkIds().toArray(String[]::new))
                .param("outside", a.citationOutsideRetrieval()).param("receipt", a.receipt())
                .param("at", Timestamp.from(a.reportedAt())).update();
        for (Recipient r : a.recipients()) {
            jdbc.sql("""
                    INSERT INTO answer_recipient (answer_id, subject_id, type) VALUES (:id, :subject, :type)
                    ON CONFLICT DO NOTHING
                    """)
                    .param("id", a.answerId()).param("subject", r.subjectId()).param("type", r.type().name()).update();
        }
        a.deliveries().forEach(d -> addDelivery(a.answerId(), d));
    }

    @Override
    public Optional<Answer> find(String tenantId, String answerId) {
        return jdbc.sql("SELECT * FROM answer WHERE tenant_id = :tenant AND answer_id = :id")
                .param("tenant", tenantId).param("id", answerId).query(this::map).optional();
    }

    @Override
    public Optional<Answer> findByHash(String tenantId, String agentId, String answerHash) {
        return jdbc.sql("SELECT * FROM answer WHERE tenant_id = :tenant AND agent_id = :agent AND answer_hash = :hash")
                .param("tenant", tenantId).param("agent", agentId).param("hash", answerHash)
                .query(this::map).optional();
    }

    @Override
    public void addDelivery(String answerId, Delivery d) {
        jdbc.sql("""
                INSERT INTO answer_delivery (answer_id, channel, target, recipient_id, delivered_at)
                VALUES (:id, :channel, :target, :recipient, :at)
                """)
                .param("id", answerId).param("channel", d.channel().name()).param("target", d.target())
                .param("recipient", d.recipientId()).param("at", Timestamp.from(d.deliveredAt())).update();
    }

    private Answer map(ResultSet rs, int row) throws SQLException {
        String id = rs.getString("answer_id");
        List<Recipient> recipients = jdbc.sql("SELECT subject_id, type FROM answer_recipient WHERE answer_id = :id")
                .param("id", id)
                .query((r, n) -> new Recipient(r.getString("subject_id"), RecipientType.valueOf(r.getString("type"))))
                .list();
        List<Delivery> deliveries = jdbc.sql("SELECT * FROM answer_delivery WHERE answer_id = :id ORDER BY id")
                .param("id", id)
                .query((r, n) -> new Delivery(DeliveryChannel.valueOf(r.getString("channel")), r.getString("target"),
                        r.getString("recipient_id"), r.getTimestamp("delivered_at").toInstant()))
                .list();
        return new Answer(id, rs.getString("tenant_id"), rs.getString("subject_id"), rs.getString("agent_id"),
                rs.getString("answer_hash"), Arrays.asList((String[]) rs.getArray("request_ids").getArray()),
                Arrays.asList((String[]) rs.getArray("cited_chunk_ids").getArray()),
                rs.getBoolean("citation_outside_retrieval"), recipients, deliveries, rs.getString("receipt"),
                rs.getTimestamp("reported_at").toInstant());
    }
}
