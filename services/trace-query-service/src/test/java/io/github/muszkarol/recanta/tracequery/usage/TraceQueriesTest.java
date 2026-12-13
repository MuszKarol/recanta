package io.github.muszkarol.recanta.tracequery.usage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.tracequery.TraceQueryException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TraceQueriesTest {

    static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");

    /** Records what the queries asked for; the SQL itself is covered by the integration test. */
    static class RecordingReader implements UsageReader {
        final List<Set<String>> spaces = new ArrayList<>();
        final List<Instant[]> periods = new ArrayList<>();

        @Override
        public List<TraceRow> byDocument(String tenantId, String documentId, Set<String> s, int limit) {
            spaces.add(s);
            return List.of();
        }

        @Override
        public List<TraceRow> bySubject(String tenantId, String subjectId, int limit) {
            return List.of();
        }

        @Override
        public List<TraceRow> byRequest(String tenantId, String requestId, Set<String> s) {
            spaces.add(s);
            return List.of();
        }

        @Override
        public List<TraceRow> byAgent(String tenantId, String agentId, Set<String> s, int limit) {
            spaces.add(s);
            return List.of();
        }

        @Override
        public UsageStats stats(String tenantId, Set<String> s, Instant from, Instant to, int top) {
            spaces.add(s);
            periods.add(new Instant[] {from, to});
            return UsageStats.empty(from, to);
        }
    }

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final List<AuditEvent> audit = new ArrayList<>();
    private final RecordingReader reader = new RecordingReader();
    private final TraceQueries queries = new TraceQueries(reader, relations, audit::add, clock, 100,
            Duration.ofDays(92), 20);

    private static CallerContext user(String subject, String... scopes) {
        return new CallerContext("acme", subject, null, "console", null, null, null, Set.of(scopes));
    }

    @Test
    void limitsLookupsToSpacesTheCallerAuditsOrOwnsAndAuditsThem() {
        relations.write(List.of(
                RelationTuple.of(RelationTuple.user("dpo"), "auditor", RelationTuple.space("spc_1")),
                RelationTuple.of(RelationTuple.user("dpo"), "owner", RelationTuple.space("spc_2"))));

        queries.documentUsage(user("dpo", "trace:read"), "doc_1");
        queries.agentUsage(user("dpo", "trace:read"), "support-bot");
        queries.request(user("eve", "trace:read"), "req_1");

        assertThat(reader.spaces).containsExactly(Set.of("spc_1", "spc_2"), Set.of("spc_1", "spc_2"), Set.of());
        assertThat(audit).extracting(AuditEvent::action)
                .containsExactly("trace.document_usage", "trace.agent_usage", "trace.request");
        assertThatThrownBy(() -> queries.agentUsage(user("dpo"), "support-bot"))
                .isInstanceOf(TraceQueryException.class);
    }

    @Test
    void personSeesOwnUsageAndDpoSeesAnyone() {
        assertThat(queries.subjectUsage(user("anna"), "anna")).isEmpty();
        assertThat(queries.subjectUsage(user("dpo", "trace:subject"), "anna")).isEmpty();
        assertThatThrownBy(() -> queries.subjectUsage(user("eve"), "anna"))
                .isInstanceOf(TraceQueryException.class)
                .extracting(e -> ((TraceQueryException) e).code()).isEqualTo(TraceQueryException.Code.FORBIDDEN);
    }

    @Test
    void statsDefaultToTheLastWeekAndRefuseLongPeriods() {
        queries.stats(user("dpo", "trace:read"), null, null);

        assertThat(reader.periods).singleElement()
                .satisfies(p -> assertThat(p).containsExactly(NOW.minus(Duration.ofDays(7)), NOW));
        assertThat(audit).singleElement().satisfies(e -> assertThat(e.action()).isEqualTo("trace.stats"));
        assertThatThrownBy(() -> queries.stats(user("dpo", "trace:read"), NOW.minus(Duration.ofDays(100)), NOW))
                .extracting(e -> ((TraceQueryException) e).code()).isEqualTo(TraceQueryException.Code.INVALID);
        assertThatThrownBy(() -> queries.stats(user("dpo", "trace:read"), NOW, NOW))
                .extracting(e -> ((TraceQueryException) e).code()).isEqualTo(TraceQueryException.Code.INVALID);
    }
}
