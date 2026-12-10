package io.github.muszkarol.recanta.lineage.graph;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.model.Caller;
import io.github.muszkarol.recanta.contracts.model.Channel;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import io.github.muszkarol.recanta.contracts.model.UsedChunk;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GraphProjectorTest {

    private static final Instant T0 = Instant.parse("2026-11-20T09:00:00Z");

    private final InMemoryGraph graph = new InMemoryGraph();
    private final GraphProjector projector = new GraphProjector(graph);

    private static KnowledgeUsageEvent usage(UsageType type, Caller caller, List<UsedChunk> chunks) {
        return new KnowledgeUsageEvent("evt_1", T0, type, "req_1", null, Channel.MCP, "search_knowledge", "grt_1",
                "h".repeat(64), caller, chunks, type == UsageType.DENIED ? "NO_GRANT" : null);
    }

    @Test
    void keepsRetrievalsUnderTheAgentThatActed() {
        var delegated = new Caller("acme", "anna", "support-bot", "mcp-client", "customer-support", null, null,
                List.of());
        var chunk = new UsedChunk("spc_1", "doc_1", "ver_1", "chk_1_000", 1, 1, 0.9f);

        projector.on(usage(UsageType.RETRIEVED, delegated, List.of(chunk)));
        projector.on(usage(UsageType.DENIED, delegated, List.of()));

        assertThat(graph.usages).containsExactly(new UsageEdge("req_1", "chk_1_000", "support-bot", "anna", T0));
    }

    @Test
    void recordsOnlyDataCategoriesThatWereFound() {
        projector.on(new DocumentPiiProcessed("acme", "doc_1", "ver_1", "s3://x", Map.of("PESEL", 2, "IBAN", 0),
                2, 0, T0));

        assertThat(graph.categories.get("ver_1")).containsExactly("PESEL");
    }

    @Test
    void fallsBackToClientThenSubjectForAgentIdentity() {
        assertThat(GraphProjector.agentId(new Caller("acme", "svc", null, "batch", null, null, null, List.of())))
                .isEqualTo("batch");
        assertThat(GraphProjector.agentId(new Caller("acme", "svc", null, null, null, null, null, List.of())))
                .isEqualTo("svc");
    }
}
