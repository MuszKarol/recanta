package io.github.muszkarol.recanta.recall.adapter.out.lineage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class LineageImpactClientTest {

    private static final String REPORT = """
            {"impactId":"imp_1","scope":{"recallId":"rcl_1","versionIds":["ver_1"]},
             "targets":[{"spaceId":"spc_1","documentId":"doc_1","versionId":"ver_1","chunkIds":["chk_1"]}],
             "summary":{"agents":1,"users":2,"external":0,"answers":3,"citedAnswers":2,"artifacts":0,"requests":4,
                        "dataSubjects":1,"dataCategories":["CONTACT"],"exposureCounts":{"DELIVERED":2},
                        "depthReached":1,"truncated":false},
             "computedAt":"2026-12-01T10:00:00Z","computedBy":"recall-service","hash":"%s"}
            """.formatted("a".repeat(64));

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://lineage");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final LineageImpactClient client = new LineageImpactClient(builder.build(), tenant -> "lineage");

    @Test
    void computesImpactForTheRecallScope() {
        server.expect(requestTo("http://lineage/api/impact")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"recallId":"rcl_1","versionIds":["ver_1"],"documentIds":[],"spaceIds":[],"agentIds":[]}
                        """))
                .andRespond(withSuccess(REPORT, MediaType.APPLICATION_JSON));

        ImpactClient.Impact impact = client.compute("acme", "rcl_1",
                new RecallScope(List.of("ver_1"), List.of(), List.of(), List.of(), null, null));

        assertThat(impact.impactId()).isEqualTo("imp_1");
        assertThat(impact.targets()).extracting(ImpactClient.Target::spaceId).containsExactly("spc_1");
        assertThat(impact.summary().dataSubjects()).isEqualTo(1);
        assertThat(impact.summary().exposureCounts()).containsEntry("DELIVERED", 2L);
        server.verify();
    }

    @Test
    void readsDerivedTargetsAndReportsWithoutDepth() {
        server.expect(requestTo("http://lineage/api/impact/imp_1")).andRespond(withSuccess(REPORT.replace(
                "\"targets\":[", "\"targets\":[{\"spaceId\":\"spc_2\",\"documentId\":\"doc_9\","
                        + "\"versionId\":\"ver_9\",\"chunkIds\":[],\"depth\":1,\"viaAnswerIds\":[\"ans_1\"]},"),
                MediaType.APPLICATION_JSON));

        ImpactClient.Impact impact = client.get("acme", "imp_1");

        assertThat(impact.targets()).extracting(ImpactClient.Target::versionId, ImpactClient.Target::depth,
                ImpactClient.Target::viaAnswerIds)
                .containsExactly(tuple("ver_9", 1, List.of("ans_1")), tuple("ver_1", 0, List.of()));
        server.verify();
    }

    @Test
    void pagesExposuresWithFilters() {
        server.expect(requestTo("http://lineage/api/impact/imp_1/exposures?minLevel=DELIVERED&type=USER&page=1&size=50"))
                .andRespond(withSuccess("""
                        {"items":[{"type":"USER","partyId":"anna","level":"DELIVERED","answerIds":["ans_1"],
                          "agentIds":["support-bot"],"requests":1,"firstAt":"2026-11-01T10:00:00Z",
                          "lastAt":"2026-11-01T10:00:00Z"}],"page":1,"size":50,"total":51}
                        """, MediaType.APPLICATION_JSON));

        ImpactClient.ExposurePage page = client.exposures("acme", "imp_1", ExposureLevel.DELIVERED, "USER", 1, 50);

        assertThat(page.items()).extracting(ImpactClient.Exposure::partyId).containsExactly("anna");
        assertThat(page.total()).isEqualTo(51);
        server.verify();
    }
}
