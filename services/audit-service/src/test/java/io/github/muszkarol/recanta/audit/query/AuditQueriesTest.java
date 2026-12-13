package io.github.muszkarol.recanta.audit.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.audit.log.AuditEntry;
import io.github.muszkarol.recanta.audit.log.AuditLog;
import io.github.muszkarol.recanta.audit.log.AuditVerifier;
import io.github.muszkarol.recanta.audit.log.ChainedEntry;
import io.github.muszkarol.recanta.audit.log.InMemoryAuditStore;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AuditQueriesTest {

    static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    private final InMemoryAuditStore store = new InMemoryAuditStore();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final AuditLog log = new AuditLog(store, clock);
    private final AuditQueries queries = new AuditQueries(store, log,
            new AuditVerifier(store, new InMemoryObjectStorage(), JsonMapper.builder().build()), 50, clock);

    @Test
    void searchingIsRecordedInTheLogItself() {
        log.append(new AuditEntry("acme", "evt_1", NOW, "grant-service", "USER", "anna", "grant.approved", "grant",
                "grt_1", "APPROVED", null, Map.of()));

        List<ChainedEntry> rows = queries.search(auditor(), new AuditFilter(null, "grant.", null, null, null, null,
                null, null), 10);

        assertThat(rows).singleElement().satisfies(r -> assertThat(r.entry().action()).isEqualTo("grant.approved"));
        assertThat(store.entries.getLast().entry()).satisfies(e -> {
            assertThat(e.action()).isEqualTo("audit.searched");
            assertThat(e.actorId()).isEqualTo("adam");
            assertThat(e.attributes()).containsEntry("actionPrefix", "grant.").containsEntry("rows", "1");
        });
    }

    @Test
    void needsTheReadScope() {
        CallerContext steward = new CallerContext("acme", "anna", null, "console", null, "sid", "jti",
                Set.of("trace:read"));

        assertThatThrownBy(() -> queries.search(steward, AuditFilter.none(), 10))
                .isInstanceOf(AuditAccessException.class);
        assertThatThrownBy(() -> queries.verify(steward)).isInstanceOf(AuditAccessException.class);
        assertThat(store.entries).isEmpty();
    }

    @Test
    void verificationIsRecordedToo() {
        AuditVerifier.Result result = queries.verify(auditor());

        assertThat(result.intact()).isTrue();
        assertThat(store.entries).singleElement()
                .satisfies(e -> assertThat(e.entry().action()).isEqualTo("audit.verified"));
    }

    private static CallerContext auditor() {
        return new CallerContext("acme", "adam", null, "console", null, "sid", "jti", Set.of("audit:read"));
    }
}
