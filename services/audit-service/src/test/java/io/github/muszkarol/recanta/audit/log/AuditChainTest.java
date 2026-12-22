package io.github.muszkarol.recanta.audit.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import io.github.muszkarol.recanta.commons.schedule.ClusterLock;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AuditChainTest {

    static final Instant NOW = Instant.parse("2026-12-11T10:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryAuditStore store = new InMemoryAuditStore();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final JsonMapper json = JsonMapper.builder().build();
    private final AuditLog log = new AuditLog(store, clock);
    private final AuditVerifier verifier = new AuditVerifier(store, storage, json);
    private final AuditAnchoring anchoring = anchoring((name, job) -> {
        job.run();
        return true;
    });

    private AuditAnchoring anchoring(ClusterLock lock) {
        return new AuditAnchoring(store, storage, "recanta-audit-archive", 2, json, clock, lock);
    }

    static AuditEntry entry(String eventId, String action) {
        return new AuditEntry("acme", eventId, NOW, "grant-service", "USER", "anna", action, "grant", "grt_1",
                "APPROVED", null, Map.of("agentId", "support-bot"));
    }

    @Test
    void chainsEntriesInOrder() {
        ChainedEntry first = log.append(entry("evt_1", "grant.requested"));
        ChainedEntry second = log.append(entry("evt_2", "grant.approved"));

        assertThat(first.seq()).isEqualTo(1);
        assertThat(first.prevHash()).isEqualTo(HashChain.GENESIS);
        assertThat(second.prevHash()).isEqualTo(first.hash());
        assertThat(verifier.verify("acme")).satisfies(r -> {
            assertThat(r.intact()).isTrue();
            assertThat(r.checked()).isEqualTo(2);
        });
    }

    @Test
    void valuesCannotMoveBetweenFields() {
        var a = new AuditEntry("acme", "evt_1", NOW, "svc", "USER", "anna", "x|y", "grant", "g", null, null,
                Map.of());
        var b = new AuditEntry("acme", "evt_1", NOW, "svc", "USER", "anna|x", "y", "grant", "g", null, null,
                Map.of());

        assertThat(a.canonical()).isNotEqualTo(b.canonical());
    }

    @Test
    void detectsAnEditedEntry() {
        log.append(entry("evt_1", "grant.requested"));
        ChainedEntry second = log.append(entry("evt_2", "grant.approved"));
        log.append(entry("evt_3", "grant.revoked"));

        AuditEntry edited = new AuditEntry("acme", "evt_2", NOW, "grant-service", "USER", "dana", "grant.approved",
                "grant", "grt_1", "APPROVED", null, Map.of("agentId", "support-bot"));
        store.overwrite(2, new ChainedEntry(edited, 2, NOW, second.prevHash(), second.hash()));

        assertThat(verifier.verify("acme").firstBrokenSeq()).isEqualTo(2);
    }

    @Test
    void leavesAnchoringToTheReplicaThatHoldsTheLock() {
        log.append(entry("evt_1", "grant.requested"));

        anchoring((name, job) -> false).anchorAll();

        assertThat(store.lastAnchor("acme")).isEmpty();
    }

    @Test
    void anchorsInBatchesAndContinuesFromTheLastAnchor() {
        for (int i = 1; i <= 5; i++) {
            log.append(entry("evt_" + i, "grant.approved"));
        }

        anchoring.anchorAll();

        assertThat(store.anchors).extracting(Anchor::firstSeq, Anchor::lastSeq)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1L, 2L),
                        org.assertj.core.groups.Tuple.tuple(3L, 4L), org.assertj.core.groups.Tuple.tuple(5L, 5L));
        assertThat(new String(storage.get(store.anchors.getFirst().manifestUri())))
                .contains("\"lastSeq\":2", store.entry("acme", 2).orElseThrow().hash());
        assertThat(anchoring.anchor("acme")).isEmpty();
        assertThat(verifier.verify("acme")).satisfies(r -> {
            assertThat(r.intact()).isTrue();
            assertThat(r.anchorsChecked()).isEqualTo(3);
        });
    }

    @Test
    void anAnchorCatchesAChainRewrittenAsAWhole() {
        log.append(entry("evt_1", "grant.requested"));
        log.append(entry("evt_2", "grant.approved"));
        anchoring.anchorAll();

        List<ChainedEntry> rewritten = new ArrayList<>();
        String previous = HashChain.GENESIS;
        for (ChainedEntry e : List.copyOf(store.entries)) {
            AuditEntry forged = e.seq() == 2 ? new AuditEntry("acme", "evt_2", NOW, "grant-service", "USER",
                    "mallory", "grant.approved", "grant", "grt_1", "APPROVED", null, Map.of()) : e.entry();
            String hash = HashChain.link(previous, forged.canonical());
            rewritten.add(new ChainedEntry(forged, e.seq(), e.recordedAt(), previous, hash));
            previous = hash;
        }
        rewritten.forEach(e -> store.overwrite(e.seq(), e));

        AuditVerifier.Result result = verifier.verify("acme");
        assertThat(result.firstBrokenSeq()).isNull();
        assertThat(result.firstMismatchedAnchorSeq()).isEqualTo(2);
        assertThat(result.intact()).isFalse();
    }

    @Test
    void refusesToAnchorABrokenChain() {
        log.append(entry("evt_1", "grant.requested"));
        ChainedEntry second = log.append(entry("evt_2", "grant.approved"));
        store.overwrite(2, new ChainedEntry(entry("evt_2", "grant.revoked"), 2, NOW, second.prevHash(),
                second.hash()));

        assertThatThrownBy(() -> anchoring.anchor("acme")).hasMessageContaining("broken at seq 2");
        assertThat(store.anchors).isEmpty();
    }
}
