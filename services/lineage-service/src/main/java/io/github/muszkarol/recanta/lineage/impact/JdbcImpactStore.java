package io.github.muszkarol.recanta.lineage.impact;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public class JdbcImpactStore implements ImpactStore {

    private static final TypeReference<List<Target>> TARGETS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public JdbcImpactStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void save(ImpactReport r) {
        jdbc.sql("""
                INSERT INTO impact_report (impact_id, tenant_id, scope, targets, summary, computed_at, computed_by,
                    hash)
                VALUES (:id, :tenant, CAST(:scope AS JSONB), CAST(:targets AS JSONB), CAST(:summary AS JSONB), :at,
                    :by, :hash)
                """)
                .param("id", r.impactId()).param("tenant", r.tenantId())
                .param("scope", json.writeValueAsString(r.scope()))
                .param("targets", json.writeValueAsString(r.targets()))
                .param("summary", json.writeValueAsString(r.summary()))
                .param("at", Timestamp.from(r.computedAt())).param("by", r.computedBy()).param("hash", r.hash())
                .update();
        int position = 0;
        for (Exposure e : r.exposures()) {
            jdbc.sql("""
                    INSERT INTO impact_exposure (impact_id, position, party_type, party_id, level, level_rank,
                        answer_ids, agent_ids, requests, first_at, last_at)
                    VALUES (:id, :position, :type, :party, :level, :rank, :answers, :agents, :requests, :first, :last)
                    """)
                    .param("id", r.impactId()).param("position", position++).param("type", e.type().name())
                    .param("party", e.partyId()).param("level", e.level().name()).param("rank", e.level().ordinal())
                    .param("answers", e.answerIds().toArray(String[]::new))
                    .param("agents", e.agentIds().toArray(String[]::new)).param("requests", e.requests())
                    .param("first", Timestamp.from(e.firstAt())).param("last", Timestamp.from(e.lastAt())).update();
        }
    }

    @Override
    public Optional<ImpactReport> find(String tenantId, String impactId, boolean withExposures) {
        return jdbc.sql("SELECT * FROM impact_report WHERE tenant_id = :tenant AND impact_id = :id")
                .param("tenant", tenantId).param("id", impactId)
                .query((rs, n) -> report(rs, withExposures ? allExposures(impactId) : List.of()))
                .optional();
    }

    @Override
    public ExposurePage exposures(String tenantId, String impactId, @Nullable ExposureLevel minLevel,
            @Nullable PartyType type, int page, int size) {
        String where = """
                FROM impact_exposure e JOIN impact_report r ON r.impact_id = e.impact_id
                WHERE r.tenant_id = :tenant AND e.impact_id = :id AND e.level_rank >= :rank
                  AND (CAST(:type AS VARCHAR) IS NULL OR e.party_type = :type)
                """;
        int rank = minLevel == null ? 0 : minLevel.ordinal();
        String typeName = type == null ? null : type.name();
        long total = jdbc.sql("SELECT count(*) " + where)
                .param("tenant", tenantId).param("id", impactId).param("rank", rank).param("type", typeName)
                .query(Long.class).single();
        List<Exposure> items = jdbc.sql("SELECT e.* " + where + " ORDER BY e.position LIMIT :limit OFFSET :offset")
                .param("tenant", tenantId).param("id", impactId).param("rank", rank).param("type", typeName)
                .param("limit", size).param("offset", (long) page * size)
                .query(JdbcImpactStore::exposure).list();
        return new ExposurePage(items, page, size, total);
    }

    private List<Exposure> allExposures(String impactId) {
        return jdbc.sql("SELECT * FROM impact_exposure WHERE impact_id = :id ORDER BY position")
                .param("id", impactId).query(JdbcImpactStore::exposure).list();
    }

    private ImpactReport report(ResultSet rs, List<Exposure> exposures) throws SQLException {
        return new ImpactReport(rs.getString("impact_id"), rs.getString("tenant_id"),
                json.readValue(rs.getString("scope"), ImpactScope.class),
                json.readValue(rs.getString("targets"), TARGETS),
                json.readValue(rs.getString("summary"), ImpactSummary.class), exposures,
                rs.getTimestamp("computed_at").toInstant(), rs.getString("computed_by"), rs.getString("hash"));
    }

    private static Exposure exposure(ResultSet rs, int row) throws SQLException {
        return new Exposure(PartyType.valueOf(rs.getString("party_type")), rs.getString("party_id"),
                ExposureLevel.valueOf(rs.getString("level")),
                List.of((String[]) rs.getArray("answer_ids").getArray()),
                List.of((String[]) rs.getArray("agent_ids").getArray()), rs.getInt("requests"),
                rs.getTimestamp("first_at").toInstant(), rs.getTimestamp("last_at").toInstant());
    }
}
