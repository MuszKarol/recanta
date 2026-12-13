package io.github.muszkarol.recanta.trace.chain;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.ANNA;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.model.Channel;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class TraceChainTest {

    private final InMemoryTraceStore store = new InMemoryTraceStore();
    private final TraceRecorder recorder = new TraceRecorder(store, Clock.fixed(NOW, ZoneOffset.UTC));
    private final UsageIngestService ingest = new UsageIngestService(recorder);
    private final ChainVerifier verifier = new ChainVerifier(store);

    @Test
    void writesOneRowPerChunkAndChainsThem() {
        ingest.ingest(retrieved("evt_1", "req_1", "chk_1", "chk_2"));
        ingest.ingest(new KnowledgeUsageEvent("evt_2", NOW, UsageType.DENIED, "req_2", null, Channel.REST,
                "search", null, "b".repeat(64), ANNA, List.of(), "NO_GRANT"));

        assertThat(store.rows).extracting(ChainedRecord::seq).containsExactly(1L, 2L, 3L);
        assertThat(store.rows.getFirst().prevHash()).isEqualTo(HashChain.GENESIS);
        assertThat(store.rows.get(1).prevHash()).isEqualTo(store.rows.getFirst().hash());
        assertThat(store.rows.get(2).record().denialReason()).isEqualTo("NO_GRANT");
        assertThat(store.rows.get(2).record().chunkId()).isNull();
        assertThat(store.heads.get("acme").lastHash()).isEqualTo(store.rows.getLast().hash());
        assertThat(verifier.verify("acme").intact()).isTrue();
    }

    @Test
    void detectsATamperedRow() {
        ingest.ingest(retrieved("evt_1", "req_1", "chk_1", "chk_2", "chk_3"));
        ChainedRecord original = store.rows.get(1);
        UsageRecord r = original.record();
        UsageRecord forged = new UsageRecord(r.tenantId(), r.eventId(), r.occurredAt(), r.type(), r.requestId(),
                r.traceId(), "someone-else", r.actorId(), r.clientId(), r.purpose(), r.channel(), r.toolName(),
                r.grantId(), r.queryHash(), r.spaceId(), r.documentId(), r.versionId(), r.chunkId(),
                r.classification(), r.rank(), r.score(), r.denialReason());
        store.rows.set(1, new ChainedRecord(forged, original.seq(), original.prevHash(), original.hash()));

        ChainVerifier.Result result = verifier.verify("acme");

        assertThat(result.intact()).isFalse();
        assertThat(result.firstBrokenSeq()).isEqualTo(2L);
    }

    @Test
    void verifiesFromTheOldestRowLeftAfterRetention() {
        ingest.ingest(retrieved("evt_1", "req_1", "chk_1", "chk_2", "chk_3"));
        store.rows.removeFirst();

        assertThat(verifier.verify("acme")).satisfies(r -> {
            assertThat(r.intact()).isTrue();
            assertThat(r.checked()).isEqualTo(2);
        });
    }
}
