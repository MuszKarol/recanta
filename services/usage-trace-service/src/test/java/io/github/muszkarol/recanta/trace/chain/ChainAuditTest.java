package io.github.muszkarol.recanta.trace.chain;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.trace.TraceException;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChainAuditTest {

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryTraceStore store = new InMemoryTraceStore();
    private final List<AuditEvent> audit = new ArrayList<>();
    private final ChainAudit chain = new ChainAudit(new ChainVerifier(store), audit::add, clock);

    private static CallerContext user(String... scopes) {
        return new CallerContext("acme", "admin", null, "console", null, null, null, Set.of(scopes));
    }

    @Test
    void verifiesTheTenantChainAndAuditsTheCheck() {
        new UsageIngestService(new TraceRecorder(store, clock)).ingest(retrieved("evt_1", "req_1", "chk_1"));

        assertThat(chain.verify(user("trace:verify"))).satisfies(r -> {
            assertThat(r.intact()).isTrue();
            assertThat(r.checked()).isEqualTo(1);
        });
        assertThat(audit).singleElement().satisfies(e -> assertThat(e.action()).isEqualTo("trace.verified"));
        assertThatThrownBy(() -> chain.verify(user("trace:read"))).isInstanceOf(TraceException.class);
    }
}
