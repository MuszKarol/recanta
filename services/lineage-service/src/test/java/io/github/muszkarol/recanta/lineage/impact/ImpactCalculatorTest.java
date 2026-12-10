package io.github.muszkarol.recanta.lineage.impact;

import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.T0;
import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.TENANT;
import static io.github.muszkarol.recanta.lineage.impact.LineageFixtures.versionScope;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.muszkarol.recanta.lineage.graph.Derivation;
import io.github.muszkarol.recanta.lineage.graph.InMemoryGraph;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImpactCalculatorTest {

    private static final Instant NOW = T0.plusSeconds(86_400);

    @Test
    void followsKnowledgeToRecipientsArtifactsAndDerivedVersions() {
        ImpactCalculator.Result result = new ImpactCalculator(LineageFixtures.graph())
                .compute(TENANT, versionScope("ver_1"), NOW, 3);

        assertThat(result.exposures()).extracting(Exposure::type, Exposure::partyId, Exposure::level).containsExactly(
                tuple(PartyType.AGENT, "hr-bot", ExposureLevel.CITED),
                tuple(PartyType.AGENT, "sales-bot", ExposureLevel.RETRIEVED),
                tuple(PartyType.AGENT, "support-bot", ExposureLevel.CITED),
                tuple(PartyType.USER, "anna", ExposureLevel.CITED),
                tuple(PartyType.USER, "bob", ExposureLevel.RETRIEVED),
                tuple(PartyType.USER, "carol", ExposureLevel.RETRIEVED),
                tuple(PartyType.USER, "dave", ExposureLevel.DELIVERED),
                tuple(PartyType.USER, "erin", ExposureLevel.CITED),
                tuple(PartyType.EXTERNAL, "cust-7", ExposureLevel.DELIVERED),
                tuple(PartyType.ARTIFACT, "https://desk.acme.test/T-1", ExposureLevel.PROPAGATED),
                tuple(PartyType.DOCUMENT_VERSION, "ver_9", ExposureLevel.PROPAGATED));
        ImpactSummary s = result.summary();
        assertThat(s.agents()).isEqualTo(3);
        assertThat(s.users()).isEqualTo(5);
        assertThat(s.external()).isEqualTo(1);
        assertThat(s.answers()).isEqualTo(3);
        assertThat(s.citedAnswers()).isEqualTo(2);
        assertThat(s.artifacts()).isEqualTo(2);
        assertThat(s.requests()).isEqualTo(4);
        assertThat(s.dataSubjects()).isEqualTo(3);
        assertThat(s.dataCategories()).containsExactly("EMAIL", "PESEL", "PHONE");
        assertThat(s.depthReached()).isEqualTo(1);
        assertThat(s.truncated()).isFalse();
        assertThat(result.targets()).extracting(Target::versionId, Target::depth, Target::viaAnswerIds)
                .containsExactly(tuple("ver_1", 0, List.of()), tuple("ver_9", 1, List.of("ans_1")));
        assertThat(result.targets().getFirst().chunkIds()).containsExactly("chk_1_000", "chk_1_001");
        assertThat(result.targets().getLast().chunkIds()).containsExactly("chk_9_000");
    }

    @Test
    void blocksDerivedVersionsThatAreNotIndexedYet() {
        InMemoryGraph graph = LineageFixtures.graph();
        graph.putDerivation(TENANT, new Derivation("ans_1", "spc_3", "doc_5", "ver_5", T0.plusSeconds(4000)));

        ImpactCalculator.Result result = new ImpactCalculator(graph).compute(TENANT, versionScope("ver_1"), NOW, 3);

        assertThat(result.targets()).filteredOn(Target::derived).extracting(Target::versionId, Target::chunkIds)
                .contains(tuple("ver_5", List.of()), tuple("ver_9", List.of("chk_9_000")));
    }

    @Test
    void theDepthLimitAlsoLimitsTargets() {
        ImpactCalculator.Result result = new ImpactCalculator(LineageFixtures.graph())
                .compute(TENANT, versionScope("ver_1"), NOW, 0);

        assertThat(result.targets()).extracting(Target::versionId).containsExactly("ver_1");
    }

    @Test
    void carriesAnswerAndAgentDetailsForNotifications() {
        ImpactCalculator.Result result = new ImpactCalculator(LineageFixtures.graph())
                .compute(TENANT, versionScope("ver_1"), NOW, 3);

        Exposure customer = result.exposures().stream().filter(e -> e.partyId().equals("cust-7")).findFirst()
                .orElseThrow();
        assertThat(customer.answerIds()).containsExactly("ans_1");
        assertThat(customer.agentIds()).containsExactly("support-bot");
        assertThat(customer.firstAt()).isEqualTo(T0.plusSeconds(5));
        assertThat(customer.lastAt()).isEqualTo(T0.plusSeconds(10));
    }

    @Test
    void stopsAtTheDepthLimitAndSaysSo() {
        ImpactCalculator.Result result = new ImpactCalculator(LineageFixtures.graph())
                .compute(TENANT, versionScope("ver_1"), NOW, 0);

        assertThat(result.summary().truncated()).isTrue();
        assertThat(result.exposures()).extracting(Exposure::partyId).doesNotContain("hr-bot", "dave")
                .contains("ver_9");
    }

    @Test
    void survivesCyclesBetweenAnswersAndVersions() {
        InMemoryGraph graph = LineageFixtures.graph();
        graph.putDerivation(TENANT, new Derivation("ans_4", "spc_1", "doc_1", "ver_1", T0.plusSeconds(9000)));

        ImpactCalculator.Result result = new ImpactCalculator(graph).compute(TENANT, versionScope("ver_1"), NOW, 5);

        assertThat(result.summary().depthReached()).isEqualTo(1);
        assertThat(result.exposures()).extracting(Exposure::partyId).contains("ver_1", "ver_9");
    }

    @Test
    void narrowsToTheWindowAndAgents() {
        var scope = new ImpactScope("rcl_1", List.of(), List.of("doc_1"), List.of(), List.of("support-bot"),
                T0.minusSeconds(3600), null, null);

        ImpactCalculator.Result result = new ImpactCalculator(LineageFixtures.graph()).compute(TENANT, scope, NOW, 3);

        assertThat(result.exposures()).extracting(Exposure::partyId)
                .doesNotContain("sales-bot", "bob", "hr-bot", "dave").contains("support-bot", "cust-7", "ver_9");
    }

    @Test
    void emptyReachIsAValidAnswer() {
        ImpactCalculator.Result result = new ImpactCalculator(new InMemoryGraph())
                .compute(TENANT, versionScope("ver_x"), NOW, 3);

        assertThat(result.exposures()).isEmpty();
        assertThat(result.targets()).isEmpty();
        assertThat(result.summary().exposureCounts()).containsEntry(ExposureLevel.RETRIEVED, 0L);
    }
}
