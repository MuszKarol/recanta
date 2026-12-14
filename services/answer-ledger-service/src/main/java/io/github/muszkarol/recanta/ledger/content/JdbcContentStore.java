package io.github.muszkarol.recanta.ledger.content;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcContentStore implements ContentStore {

    private final JdbcClient jdbc;

    public JdbcContentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(SealedContent c) {
        jdbc.sql("""
                INSERT INTO answer_content (answer_id, tenant_id, question_ct, answer_ct, purpose, on_behalf_of, stored_at,
                    expires_at)
                VALUES (:id, :tenant, :question, :answer, :purpose, :onBehalfOf, :stored, :expires)
                ON CONFLICT (answer_id) DO NOTHING
                """)
                .param("id", c.answerId()).param("tenant", c.tenantId()).param("question", c.questionCiphertext())
                .param("answer", c.answerCiphertext()).param("purpose", c.purpose()).param("onBehalfOf", c.onBehalfOf()).param("stored", Timestamp.from(c.storedAt()))
                .param("expires", Timestamp.from(c.expiresAt())).update();
    }

    @Override
    public Optional<SealedContent> find(String tenantId, String answerId, Instant now) {
        return jdbc.sql("""
                SELECT * FROM answer_content
                WHERE tenant_id = :tenant AND answer_id = :id AND expires_at > :now
                """)
                .param("tenant", tenantId).param("id", answerId).param("now", Timestamp.from(now))
                .query((rs, n) -> new SealedContent(rs.getString("answer_id"), rs.getString("tenant_id"),
                        rs.getString("question_ct"), rs.getString("answer_ct"), rs.getString("purpose"),
                        rs.getString("on_behalf_of"),
                        rs.getTimestamp("stored_at").toInstant(), rs.getTimestamp("expires_at").toInstant()))
                .optional();
    }

    @Override
    public int purgeExpired(Instant now) {
        return jdbc.sql("DELETE FROM answer_content WHERE expires_at <= :now")
                .param("now", Timestamp.from(now)).update();
    }
}
