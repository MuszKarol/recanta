package io.github.muszkarol.recanta.commons.testing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("extended")
class OpenApiContractTest {

    private final OpenApiContract contract = OpenApiContract.knowledgeApi();

    @Test
    void matchesPathTemplates() {
        assertThat(contract.operation("POST", "/api/knowledge/revocations/rev_1/ack")).get()
                .extracting(OpenApiContract.Operation::template)
                .isEqualTo("/api/knowledge/revocations/{revocationId}/ack");
        assertThat(contract.operation("POST", "/api/knowledge/revocations/rev_1/ack/more")).isEmpty();
        assertThat(contract.operation("DELETE", "/api/knowledge/search")).isEmpty();
    }

    @Test
    void acceptsAValidRequest() {
        assertThat(contract.requestViolations("POST", "/api/knowledge/search",
                "{\"query\":\"refunds\",\"spaces\":[\"spc_1\"],\"topK\":5}")).isEmpty();
    }

    @Test
    void reportsEveryKindOfViolation() {
        assertThat(contract.requestViolations("POST", "/api/knowledge/search",
                "{\"spaces\":\"spc_1\",\"topK\":99,\"debug\":true}"))
                .containsExactlyInAnyOrder("request.query is required", "request.spaces should be array but is STRING",
                        "request.topK is above 50", "request.debug is not in the contract");
        assertThat(contract.requestViolations("POST", "/api/knowledge/answers",
                "{\"requestIds\":[],\"answerHash\":\"XYZ\",\"citedChunkIds\":[],"
                        + "\"recipients\":[{\"subjectId\":\"u\",\"type\":\"ROBOT\"}]}"))
                .containsExactlyInAnyOrder("request.requestIds has fewer than 1 items",
                        "request.answerHash does not match ^[0-9a-f]{64}$",
                        "request.recipients[0].type = \"ROBOT\" is not one of [USER, AGENT, EXTERNAL]");
    }

    @Test
    void reportsUndocumentedPathsAndStatuses() {
        assertThat(contract.responseViolations("GET", "/api/knowledge/secrets", 200, "{}"))
                .containsExactly("GET /api/knowledge/secrets is not in the contract");
        assertThat(contract.responseViolations("GET", "/api/knowledge/spaces", 418, ""))
                .containsExactly("GET /api/knowledge/spaces does not document status 418");
    }

    @Test
    void allowsAbsentOrNullOptionalProperties() {
        assertThat(contract.responseViolations("GET", "/api/knowledge/spaces", 200,
                "[{\"spaceId\":\"spc_1\",\"name\":null}]")).isEmpty();
    }
}
