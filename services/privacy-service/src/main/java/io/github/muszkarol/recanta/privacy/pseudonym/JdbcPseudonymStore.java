package io.github.muszkarol.recanta.privacy.pseudonym;

import io.github.muszkarol.recanta.privacy.detection.EntityType;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPseudonymStore implements PseudonymStore {

    private final JdbcClient jdbc;

    JdbcPseudonymStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void saveIfAbsent(Pseudonym p) {
        jdbc.sql("""
                INSERT INTO pseudonym (tenant_id, token, entity_type, ciphertext) VALUES (:tenant, :token, :type, :ct)
                ON CONFLICT DO NOTHING
                """)
                .param("tenant", p.tenantId()).param("token", p.token()).param("type", p.type().name())
                .param("ct", p.ciphertext())
                .update();
    }

    @Override
    public Optional<Pseudonym> find(String tenantId, String token) {
        return jdbc.sql("SELECT * FROM pseudonym WHERE tenant_id = :tenant AND token = :token")
                .param("tenant", tenantId).param("token", token)
                .query((rs, row) -> new Pseudonym(rs.getString("token"), rs.getString("tenant_id"),
                        EntityType.valueOf(rs.getString("entity_type")), rs.getString("ciphertext")))
                .optional();
    }

    @Override
    public List<String> versionsContaining(String tenantId, String token) {
        return jdbc.sql("""
                SELECT DISTINCT version_id FROM pii_finding WHERE tenant_id = :tenant AND token = :token
                ORDER BY version_id
                """)
                .param("tenant", tenantId).param("token", token)
                .query(String.class).list();
    }
}
