package io.github.muszkarol.recanta.steward.remediation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class RetrievalSimulatorTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://retrieval.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final RetrievalSimulator simulator = new RetrievalSimulator(builder.build(), tenant -> "remediation", 5);

    @Test
    void asksAsTheUserTheAgentActedFor() {
        server.expect(requestTo("http://retrieval.test/internal/retrieval/simulate"))
                .andExpect(content().json("""
                        {"query":"Q","userId":"anna","agentId":"support-bot","purpose":"support",
                         "versionIds":["ver_2"],"topK":5,"reason":"remediation rmr_1"}"""))
                .andRespond(withSuccess("""
                        {"results":[{"content":"14 days","citation":{"chunkId":"chk_2"},"classification":1}]}""",
                        MediaType.APPLICATION_JSON));

        List<RemediationPorts.Chunk> chunks = simulator.search("acme",
                new RemediationPorts.Stored("Q", "A", "anna", "support-bot", "anna", "support"), List.of("ver_2"),
                "remediation rmr_1");

        assertThat(chunks).containsExactly(new RemediationPorts.Chunk("chk_2", "14 days", 1));
        server.verify();
    }

    @Test
    void anAgentActingOnItsOwnIsAskedWithoutAUser() {
        server.expect(requestTo("http://retrieval.test/internal/retrieval/simulate"))
                .andExpect(content().json("{\"userId\":null,\"agentId\":\"support-bot\"}"))
                .andRespond(withSuccess("{\"results\":[]}", MediaType.APPLICATION_JSON));

        assertThat(simulator.search("acme",
                new RemediationPorts.Stored("Q", "A", "3f2c", "support-bot", null, null), List.of("ver_2"), "r"))
                .isEmpty();
        server.verify();
    }

    @Test
    void aForbiddenSearchMeansTheCallerMayNoLongerRead() {
        server.expect(requestTo("http://retrieval.test/internal/retrieval/simulate"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> simulator.search("acme",
                new RemediationPorts.Stored("Q", "A", "anna", "support-bot", "anna", null), List.of("ver_2"), "r"))
                .isInstanceOf(RemediationPorts.Denied.class);
    }
}
