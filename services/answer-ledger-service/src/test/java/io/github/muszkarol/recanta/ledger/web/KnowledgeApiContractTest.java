package io.github.muszkarol.recanta.ledger.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.muszkarol.recanta.commons.testing.OpenApiContract;
import io.github.muszkarol.recanta.ledger.answer.AnswerReceipt;
import io.github.muszkarol.recanta.ledger.answer.AnswerService;
import io.github.muszkarol.recanta.ledger.content.AnswerContents;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptIssuer;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Provider side of the Knowledge API contract for answer reports, deliveries and stored content. */
@Tag("extended")
@WebMvcTest(controllers = AnswerController.class)
class KnowledgeApiContractTest {

    private static final OpenApiContract CONTRACT = OpenApiContract.knowledgeApi();
    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AnswerService answers;

    @MockitoBean
    AnswerContents contents;

    @MockitoBean
    ReceiptIssuer receipts;

    @MockitoBean
    Clock clock;

    private static RequestPostProcessor agent() {
        return jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme"));
    }

    @Test
    void reportAnswer() throws Exception {
        given(answers.report(any(), any())).willReturn(new AnswerReceipt("ans_1", "a.b.c", false, true));

        CONTRACT.assertExchange(mvc.perform(post("/api/knowledge/answers").with(agent())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"requestIds":["req_1"],"answerHash":"%s","citedChunkIds":["chk_1"],
                         "recipients":[{"subjectId":"anna","type":"USER"}],
                         "deliveries":[{"channel":"EMAIL","target":"ticket-7","recipientId":"anna",
                                        "deliveredAt":"2026-12-01T10:00:00Z"}],
                         "question":"How long for refunds?","answer":"30 days."}
                        """.formatted("f".repeat(64)))).andReturn());
    }

    @Test
    void addDelivery() throws Exception {
        CONTRACT.assertExchange(mvc.perform(post("/api/knowledge/answers/ans_1/deliveries").with(agent())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channel\":\"SLACK\",\"target\":\"#support\",\"recipientId\":\"anna\"}")).andReturn());
    }

    @Test
    void readAnswerContent() throws Exception {
        given(contents.reveal(any(), eq("ans_1"), eq("remediation"))).willReturn(new AnswerContents.Revealed("ans_1",
                "How long for refunds?", "30 days.", "anna", "support-bot", "anna", "customer-support",
                List.of("chk_1"), AT, AT.plusSeconds(86_400)));

        CONTRACT.assertExchange(mvc.perform(get("/api/knowledge/answers/ans_1/content")
                .param("purpose", "remediation").with(agent())).andReturn());
    }
}
