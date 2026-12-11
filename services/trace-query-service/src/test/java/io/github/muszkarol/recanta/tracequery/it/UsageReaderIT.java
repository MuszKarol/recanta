package io.github.muszkarol.recanta.tracequery.it;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.tracequery.usage.JdbcUsageReader;
import io.github.muszkarol.recanta.tracequery.usage.TraceRow;
import io.github.muszkarol.recanta.tracequery.usage.UsageStats;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class UsageReaderIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");

    static JdbcClient jdbc;
    static JdbcUsageReader reader;

    @BeforeAll
    static void seed() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/trace").load().migrate();
        jdbc = JdbcClient.create(ds);
        reader = new JdbcUsageReader(jdbc);
        insert(1, "RETRIEVED", "req_1", "support-bot", "spc_1", "doc_1", "chk_1", NOW.minus(Duration.ofHours(2)));
        insert(2, "RETRIEVED", "req_1", "support-bot", "spc_1", "doc_1", "chk_2", NOW.minus(Duration.ofHours(2)));
        insert(3, "CITED", "req_1", "support-bot", "spc_1", "doc_1", "chk_2", NOW.minus(Duration.ofHours(1)));
        insert(4, "RETRIEVED", "req_2", "sales-bot", "spc_2", "doc_2", "chk_5", NOW.minus(Duration.ofHours(1)));
        insert(5, "DENIED", "req_3", "support-bot", null, null, null, NOW.minus(Duration.ofMinutes(30)));
        insert(6, "RETRIEVED", "req_4", "support-bot", "spc_1", "doc_1", "chk_1", NOW.minus(Duration.ofDays(30)));
    }

    private static void insert(long seq, String type, String request, String agent, @Nullable String space,
            @Nullable String document, @Nullable String chunk, Instant at) {
        jdbc.sql("""
                INSERT INTO knowledge_usage (tenant_id, seq, event_id, occurred_at, type, request_id, subject_id,
                    actor_id, client_id, channel, tool_name, query_hash, space_id, document_id, chunk_id, prev_hash, hash)
                VALUES ('acme', :seq, :event, :at, :type, :request, 'anna', :agent, :agent, 'MCP', 'search_knowledge',
                    :hash, :space, :document, :chunk, :hash, :hash)
                """)
                .param("seq", seq).param("event", "evt_" + seq).param("at", Timestamp.from(at)).param("type", type)
                .param("request", request).param("agent", agent).param("hash", "0".repeat(64))
                .param("space", space).param("document", document).param("chunk", chunk)
                .update();
    }

    @Test
    void readsRowsInVisibleSpacesOnly() {
        assertThat(reader.byDocument("acme", "doc_1", Set.of("spc_1"), 10)).extracting(TraceRow::seq)
                .containsExactly(3L, 2L, 1L, 6L);
        assertThat(reader.byDocument("acme", "doc_1", Set.of("spc_2"), 10)).isEmpty();
        assertThat(reader.byDocument("acme", "doc_1", Set.of(), 10)).isEmpty();
        assertThat(reader.byAgent("acme", "support-bot", Set.of(), 10)).extracting(TraceRow::seq)
                .containsExactly(5L);
        assertThat(reader.byAgent("acme", "support-bot", Set.of("spc_1"), 2)).extracting(TraceRow::seq)
                .containsExactly(5L, 3L);
        assertThat(reader.byRequest("acme", "req_1", Set.of("spc_1"))).extracting(r -> r.record().chunkId())
                .containsExactly("chk_1", "chk_2", "chk_2");
        assertThat(reader.bySubject("acme", "anna", 10)).hasSize(6);
        assertThat(reader.bySubject("other", "anna", 10)).isEmpty();
    }

    @Test
    void countsUsagePerAgentAndDocumentInThePeriod() {
        UsageStats stats = reader.stats("acme", Set.of("spc_1", "spc_2"), NOW.minus(Duration.ofDays(1)), NOW, 10);

        assertThat(stats.byType()).containsEntry("RETRIEVED", 3L).containsEntry("CITED", 1L)
                .doesNotContainKey("DENIED");
        assertThat(stats.agents()).containsExactly(new UsageStats.AgentUsage("support-bot", 1, 2, 1),
                new UsageStats.AgentUsage("sales-bot", 1, 1, 0));
        assertThat(stats.documents()).containsExactly(new UsageStats.DocumentUsage("spc_1", "doc_1", 2, 1),
                new UsageStats.DocumentUsage("spc_2", "doc_2", 1, 0));
        assertThat(reader.stats("acme", Set.of("spc_2"), NOW.minus(Duration.ofDays(1)), NOW, 10).agents())
                .extracting(UsageStats.AgentUsage::agentId).containsExactly("sales-bot");
        assertThat(reader.stats("acme", Set.of(), NOW.minus(Duration.ofDays(1)), NOW, 10).byType()).isEmpty();
    }
}
