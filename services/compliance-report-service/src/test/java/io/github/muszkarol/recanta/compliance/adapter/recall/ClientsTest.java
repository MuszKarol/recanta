package io.github.muszkarol.recanta.compliance.adapter.recall;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ClientsTest {

    @Test
    void readsARecallIgnoringFieldsItDoesNotNeed() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://recall");
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new RecallServiceClient(builder.build(), tenant -> "platform");
        server.expect(requestTo("http://recall/api/recalls/rcl_1")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"recallId":"rcl_1","tenantId":"acme","type":"LEAK","severity":"HIGH","reason":"PESEL",
                         "scope":{"versionIds":["ver_1"]},"openedBy":"stefan","openedAt":"2026-12-01T08:30:00Z",
                         "awarenessAt":"2026-12-01T08:00:00Z","status":"ASSESSED","impactId":"imp_1",
                         "impactHash":"abc","spaceIds":[],"approvals":[]}
                        """, MediaType.APPLICATION_JSON));

        var recall = client.recall("acme", "rcl_1");

        assertThat(recall.type()).isEqualTo(RecallType.LEAK);
        assertThat(recall.awarenessAt()).isEqualTo(Instant.parse("2026-12-01T08:00:00Z"));
        assertThat(recall.impactId()).isEqualTo("imp_1");
        server.verify();
    }

    @Test
    void readsTheImpactItsCheckAndItsDataSubjects() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://lineage");
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new LineageClient(builder.build(), tenant -> "platform");
        server.expect(requestTo("http://lineage/api/impact/imp_1")).andRespond(withSuccess("""
                {"impactId":"imp_1","scope":{},"targets":[],"computedAt":"2026-12-01T08:40:00Z","computedBy":"x",
                 "hash":"abc","summary":{"agents":2,"users":3,"external":1,"answers":4,"citedAnswers":2,
                 "artifacts":0,"requests":7,"dataSubjects":5,"dataCategories":["PESEL"],
                 "exposureCounts":{"CITED":2},"depthReached":1,"truncated":false}}
                """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://lineage/api/impact/imp_1/verify"))
                .andRespond(withSuccess("{\"impactId\":\"imp_1\",\"valid\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://lineage/api/impact/imp_1/data-subjects"))
                .andRespond(withSuccess("{\"impactId\":\"imp_1\",\"tokens\":[\"tok_a\"]}",
                        MediaType.APPLICATION_JSON));

        var impact = client.impact("acme", "imp_1");

        assertThat(impact.summary().dataSubjects()).isEqualTo(5);
        assertThat(impact.summary().dataCategories()).containsExactly("PESEL");
        assertThat(client.verify("acme", "imp_1")).isTrue();
        assertThat(client.dataSubjects("acme", "imp_1")).containsExactly("tok_a");
        server.verify();
    }
}
