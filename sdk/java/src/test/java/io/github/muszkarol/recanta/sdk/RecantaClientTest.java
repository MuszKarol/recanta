package io.github.muszkarol.recanta.sdk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.sdk.model.Delivery;
import io.github.muszkarol.recanta.sdk.model.DeliveryChannel;
import io.github.muszkarol.recanta.sdk.model.Recipient;
import io.github.muszkarol.recanta.sdk.model.SearchRequest;
import io.github.muszkarol.recanta.sdk.model.SearchResponse;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RecantaClientTest {

    static final String SEARCH = """
            {"requestId":"req_1","results":[
              {"content":"Refunds within 30 days.","score":0.03,"classification":1,"extra":"ignored",
               "citation":{"documentId":"doc_1","versionId":"ver_1","chunkId":"chk_1","spaceId":"spc_1",
                           "title":"Refunds","catalogUrl":"https://recanta.test/documents/doc_1"}}]}
            """;

    private final FakeRecanta server = new FakeRecanta();
    private final RecantaClient client = RecantaClient.builder(server.url())
            .tokens(TokenProvider.of("agent-token")).model("bielik-11b").build();

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void searchSendsTokenModelAndQuery() {
        server.on("POST", "/api/knowledge/search", 200, SEARCH);

        SearchResponse response = client.search(new SearchRequest("refund period", List.of("spc_1"), 5));

        assertThat(response.requestId()).isEqualTo("req_1");
        assertThat(response.results().get(0).citation().chunkId()).isEqualTo("chk_1");
        FakeRecanta.Call call = server.calls.get(0);
        assertThat(call.header("Authorization")).isEqualTo("Bearer agent-token");
        assertThat(call.header("Recanta-Model")).isEqualTo("bielik-11b");
        assertThat(call.body()).contains("\"query\":\"refund period\"", "\"topK\":5", "\"spaces\":[\"spc_1\"]");
    }

    @Test
    void problemResponsesBecomeExceptionsWithCode() {
        server.on("POST", "/api/knowledge/search", 403,
                "{\"title\":\"Forbidden\",\"detail\":\"No active grant for space spc_9\",\"reason\":\"NO_GRANT\"}");

        assertThatThrownBy(() -> client.search("refunds"))
                .isInstanceOfSatisfying(RecantaException.class, e -> {
                    assertThat(e.status()).isEqualTo(403);
                    assertThat(e.code()).isEqualTo("NO_GRANT");
                    assertThat(e.getMessage()).isEqualTo("No active grant for space spc_9");
                });
    }

    @Test
    void redirectsAreErrorsAndNotFollowed() {
        server.on("POST", "/api/knowledge/search", 302, "");

        assertThatThrownBy(() -> client.search("refunds"))
                .isInstanceOfSatisfying(RecantaException.class, e -> assertThat(e.status()).isEqualTo(302));
        assertThat(server.calls).hasSize(1);
    }

    @Test
    void refusesIdentifiersThatAreDotSegments() {
        for (String id : List.of("", ".", "..")) {
            assertThatThrownBy(() -> client.acknowledge(id, 1)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(server.calls).isEmpty();
    }

    @Test
    void retriesOnceWithAFreshTokenAfter401() {
        AtomicInteger issued = new AtomicInteger();
        TokenProvider tokens = new TokenProvider() {
            private String current = "t0";

            @Override
            public String token() {
                return current;
            }

            @Override
            public void invalidate() {
                current = "t" + issued.incrementAndGet();
            }
        };
        RecantaClient refreshing = RecantaClient.builder(server.url()).tokens(tokens).build();
        server.on("GET", "/api/knowledge/spaces", call -> "Bearer t0".equals(call.header("Authorization"))
                ? new FakeRecanta.Reply(401, "") : new FakeRecanta.Reply(200, "[{\"spaceId\":\"spc_1\",\"maxClassification\":2}]"));

        assertThat(refreshing.spaces()).extracting("spaceId").containsExactly("spc_1");
        assertThat(issued).hasValue(1);
    }

    @Test
    void sessionSendsContentOnlyWhenAsked() {
        server.on("POST", "/api/knowledge/search", 200, SEARCH)
                .on("POST", "/api/knowledge/answers", 201, "{\"answerId\":\"ans_2\",\"receipt\":\"eyJ.x.y\","
                        + "\"citationOutsideRetrieval\":false,\"contentStored\":true}");
        AnswerSession session = client.session();
        session.search("refund period");

        var receipt = session.reportWithContent("How long can I return goods?", "Within 30 days.", List.of("chk_1"),
                List.of(Recipient.user("anna")), List.of());

        assertThat(receipt.contentStored()).isTrue();
        assertThat(server.calls("POST", "/api/knowledge/answers").get(0).body()).contains(
                "\"question\":\"How long can I return goods?\"", "\"answer\":\"Within 30 days.\"",
                "\"answerHash\":\"" + AnswerSession.sha256("Within 30 days.") + "\"");
    }

    @Test
    void sessionReportsHashRequestsAndCitations() {
        server.on("POST", "/api/knowledge/search", 200, SEARCH)
                .on("POST", "/api/knowledge/answers", 201,
                        "{\"answerId\":\"ans_1\",\"receipt\":\"eyJ.x.y\",\"citationOutsideRetrieval\":false}")
                .on("POST", "/api/knowledge/answers/ans_1/deliveries", 204, "");
        AnswerSession session = client.session();
        session.search("refund period");

        var receipt = session.report("You can return goods within 30 days.", List.of("chk_1"), Recipient.user("anna"));
        client.addDelivery(receipt.answerId(), new Delivery(DeliveryChannel.TICKET, "https://desk.test/T-1", "anna",
                Instant.parse("2026-12-01T10:00:00Z")));

        assertThat(receipt.answerId()).isEqualTo("ans_1");
        String report = server.calls("POST", "/api/knowledge/answers").get(0).body();
        assertThat(report).contains("\"requestIds\":[\"req_1\"]", "\"citedChunkIds\":[\"chk_1\"]",
                "\"answerHash\":\"" + AnswerSession.sha256("You can return goods within 30 days.") + "\"",
                "{\"subjectId\":\"anna\",\"type\":\"USER\"}").doesNotContain("30 days.\"");
        assertThat(server.calls("POST", "/api/knowledge/answers/ans_1/deliveries").get(0).body())
                .contains("\"channel\":\"TICKET\"", "\"deliveredAt\":\"2026-12-01T10:00:00Z\"");
    }

    @Test
    void sessionRefusesCitationsItDidNotRetrieve() {
        server.on("POST", "/api/knowledge/search", 200, SEARCH);
        AnswerSession session = client.session();

        assertThatThrownBy(() -> session.report("x", List.of("chk_1"), Recipient.user("anna")))
                .isInstanceOf(IllegalStateException.class);
        session.search("refunds");
        assertThatThrownBy(() -> session.report("x", List.of("chk_9"), Recipient.user("anna")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("chk_9");
        assertThat(server.calls("POST", "/api/knowledge/answers")).isEmpty();
    }

    @Test
    void hashIsLowercaseHexSha256() {
        assertThat(AnswerSession.sha256("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
