package io.github.muszkarol.recanta.trace.chain;

import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.NOW;
import static io.github.muszkarol.recanta.trace.chain.TraceFixtures.retrieved;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.schedule.ClusterLock;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChainMaintenanceTest {

    private static final ClusterLock FREE = (name, job) -> {
        job.run();
        return true;
    };
    private static final ClusterLock TAKEN = (name, job) -> false;

    private final InMemoryTraceStore store = new InMemoryTraceStore();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();

    @BeforeEach
    void record() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        new UsageIngestService(new TraceRecorder(store, clock)).ingest(retrieved("evt_1", "req_1", "chk_1"));
    }

    private ChainMaintenance after(Duration elapsed, ClusterLock lock) {
        Clock clock = Clock.fixed(NOW.plus(elapsed), ZoneOffset.UTC);
        return new ChainMaintenance(store, storage, "anchors", Duration.ofDays(30), clock, lock);
    }

    @Test
    void writesTheHeadOfEveryTenantChain() {
        after(Duration.ZERO, FREE).anchor();

        String key = "acme/" + LocalDate.ofInstant(NOW, ZoneOffset.UTC) + ".json";
        assertThat(new String(storage.get(ObjectStorage.uri("anchors", key)), StandardCharsets.UTF_8))
                .contains(store.heads.get("acme").lastHash());
    }

    @Test
    void removesOnlyRowsPastRetention() {
        after(Duration.ofDays(29), FREE).applyRetention();
        assertThat(store.rows).hasSize(1);

        after(Duration.ofDays(31), FREE).applyRetention();
        assertThat(store.rows).isEmpty();
    }

    @Test
    void doesNothingWhileAnotherReplicaHoldsTheLock() {
        ChainMaintenance maintenance = after(Duration.ofDays(31), TAKEN);

        maintenance.anchor();
        maintenance.applyRetention();

        assertThat(storage.size()).isZero();
        assertThat(store.rows).hasSize(1);
    }
}
