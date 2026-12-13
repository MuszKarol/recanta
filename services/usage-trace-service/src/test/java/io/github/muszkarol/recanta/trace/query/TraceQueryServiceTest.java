package io.github.muszkarol.recanta.trace.query;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.trace.TraceException;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.InMemoryTraceStore;
import io.github.muszkarol.recanta.trace.chain.TraceRecorder;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TraceQueryServiceTest {

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryTraceStore store = new InMemoryTraceStore();
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final List<AuditEvent> audit = new ArrayList<>();
    private final TraceQueryService queries = new TraceQueryService(store, new ChainVerifier(store), relations,
            audit::add, clock, 100);

    private static CallerContext user(String subject, String... scopes) {
        return new CallerContext("acme", subject, null, "console", null, null, null, Set.of(scopes));
    }

    @Test
    void showsDocumentUsageToAuditorsOfItsSpaceAndAuditsTheQuery() {
        new UsageIngestService(new TraceRecorder(store, clock)).ingest(retrieved("evt_1", "req_1", "chk_1", "chk_2"));
        relations.write(List.of(RelationTuple.of(RelationTuple.user("dpo"), "auditor", RelationTuple.space("spc_1"))));

        assertThat(queries.documentUsage(user("dpo", "trace:read"), "doc_1")).hasSize(2);
        assertThat(queries.documentUsage(user("eve", "trace:read"), "doc_1")).isEmpty();
        assertThatThrownBy(() -> queries.documentUsage(user("dpo"), "doc_1")).isInstanceOf(TraceException.class);
        assertThat(audit).extracting(AuditEvent::action).containsExactly("trace.document_usage",
                "trace.document_usage");
    }

    @Test
    void personSeesOwnUsageAndDpoSeesAnyone() {
        new UsageIngestService(new TraceRecorder(store, clock)).ingest(retrieved("evt_1", "req_1", "chk_1"));

        assertThat(queries.subjectUsage(user("anna"), "anna")).hasSize(1);
        assertThat(queries.subjectUsage(user("dpo", "trace:subject"), "anna")).hasSize(1);
        assertThatThrownBy(() -> queries.subjectUsage(user("eve"), "anna")).isInstanceOf(TraceException.class);
        assertThat(queries.verify(user("admin", "trace:verify")).intact()).isTrue();
    }
}
