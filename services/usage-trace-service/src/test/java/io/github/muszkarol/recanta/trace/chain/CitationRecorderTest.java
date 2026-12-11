package io.github.muszkarol.recanta.trace.chain;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.ANNA;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.contracts.events.AnswerReported;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class CitationRecorderTest {

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryTraceStore store = new InMemoryTraceStore();
    private final TraceRecorder recorder = new TraceRecorder(store, clock);
    private final CitationRecorder citations = new CitationRecorder(store, recorder);

    private static AnswerReported answer(List<String> requests, List<String> cited) {
        return new AnswerReported("ans_1", NOW, ANNA, requests, "d".repeat(64), cited, List.of(), List.of(),
                false);
    }

    @Test
    void chainsCitedChunksThatWereRetrieved() {
        new UsageIngestService(recorder).ingest(retrieved("evt_1", "req_1", "chk_1", "chk_2"));

        List<ChainedRecord> cited = citations.record(answer(List.of("req_1"), List.of("chk_2", "chk_9", "chk_2")));

        assertThat(cited).singleElement().satisfies(r -> {
            assertThat(r.record().type()).isEqualTo("CITED");
            assertThat(r.record().eventId()).isEqualTo("ans_1");
            assertThat(r.record().requestId()).isEqualTo("req_1");
            assertThat(r.record().chunkId()).isEqualTo("chk_2");
            assertThat(r.record().toolName()).isEqualTo("report_answer");
            assertThat(r.record().documentId()).isEqualTo("doc_1");
        });
        assertThat(new ChainVerifier(store).verify("acme").intact()).isTrue();
    }

    @Test
    void retriesWhileTheRetrievalIsNotTracedYet() {
        assertThatThrownBy(() -> citations.record(answer(List.of("req_late"), List.of("chk_1"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("req_late");
        assertThat(store.rows).isEmpty();
    }
}
