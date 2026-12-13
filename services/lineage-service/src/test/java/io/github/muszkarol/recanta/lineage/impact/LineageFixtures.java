package io.github.muszkarol.recanta.lineage.impact;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import io.github.muszkarol.recanta.lineage.graph.AnswerNode;
import io.github.muszkarol.recanta.lineage.graph.Derivation;
import io.github.muszkarol.recanta.lineage.graph.GraphWriter;
import io.github.muszkarol.recanta.lineage.graph.InMemoryGraph;
import io.github.muszkarol.recanta.lineage.graph.UsageEdge;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * A refund policy (ver_1) retrieved by two agents. support-bot cites it in an answer to an external customer,
 * delivered into a ticket; that answer is pasted into an HR procedure (ver_9), which hr-bot later cites in an
 * email to dave.
 */
final class LineageFixtures {

    static final String TENANT = "acme";
    static final Instant T0 = Instant.parse("2026-11-20T09:00:00Z");

    private LineageFixtures() {}

    static InMemoryGraph graph() {
        InMemoryGraph g = new InMemoryGraph();
        populate(g);
        return g;
    }

    static void populate(GraphWriter g) {
        g.putVersionChunks(TENANT, "spc_1", "doc_1", "ver_1", List.of("chk_1_000", "chk_1_001"),
                Map.of("chk_1_000", List.of("tok_a", "tok_b"), "chk_1_001", List.of("tok_b")));
        g.putDataCategories(TENANT, "ver_1", List.of("PESEL", "EMAIL"));
        g.putVersionChunks(TENANT, "spc_2", "doc_9", "ver_9", List.of("chk_9_000"),
                Map.of("chk_9_000", List.of("tok_c")));
        g.putDataCategories(TENANT, "ver_9", List.of("PHONE"));
        g.putUsages(TENANT, List.of(
                new UsageEdge("req_1", "chk_1_000", "support-bot", "anna", T0),
                new UsageEdge("req_2", "chk_1_001", "support-bot", "carol", T0.plusSeconds(60)),
                new UsageEdge("req_3", "chk_1_000", "sales-bot", "bob", T0.minusSeconds(86_400 * 30)),
                new UsageEdge("req_4", "chk_9_000", "hr-bot", "erin", T0.plusSeconds(7200))));
        g.putAnswer(TENANT, new AnswerNode("ans_1", "support-bot", "anna", T0.plusSeconds(5), List.of("req_1"),
                List.of("chk_1_000"), List.of(new Recipient("cust-7", RecipientType.EXTERNAL)),
                List.of(new Delivery(DeliveryChannel.TICKET, "https://desk.acme.test/T-1", "cust-7",
                        T0.plusSeconds(10)))));
        g.putAnswer(TENANT, new AnswerNode("ans_2", "support-bot", "carol", T0.plusSeconds(65), List.of("req_2"),
                List.of(), List.of(new Recipient("carol", RecipientType.USER)), List.of()));
        g.putDerivation(TENANT, new Derivation("ans_1", "spc_2", "doc_9", "ver_9", T0.plusSeconds(3600)));
        g.putAnswer(TENANT, new AnswerNode("ans_4", "hr-bot", "erin", T0.plusSeconds(7205), List.of("req_4"),
                List.of("chk_9_000"), List.of(),
                List.of(new Delivery(DeliveryChannel.EMAIL, "mailto:dave@acme.test", "dave", T0.plusSeconds(7210)))));
    }

    static ImpactScope versionScope(String versionId) {
        return new ImpactScope("rcl_1", List.of(versionId), List.of(), List.of(), List.of(), null, null, null);
    }
}
