package io.github.muszkarol.recanta.ledger.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.ledger.LedgerException;
import io.github.muszkarol.recanta.ledger.answer.AnswerReceipt;
import io.github.muszkarol.recanta.ledger.answer.AnswerService;
import io.github.muszkarol.recanta.ledger.content.AnswerContents;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptIssuer;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(controllers = AnswerController.class)
class AnswerControllerTest {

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

    private static MockHttpServletRequestBuilder report(String body) {
        return post("/api/knowledge/answers")
                .with(jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme")))
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void returnsReceipt() throws Exception {
        given(answers.report(any(), any())).willReturn(new AnswerReceipt("ans_1", "a.b.c", false, false));

        mvc.perform(report("{\"requestIds\":[\"req_1\"],\"answerHash\":\"" + "f".repeat(64) + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.answerId").value("ans_1"));
    }

    @Test
    void refusesAQuestionWithoutAnAnswerAndBadHashes() throws Exception {
        mvc.perform(report("{\"requestIds\":[\"req_1\"],\"answerHash\":\"" + "f".repeat(64)
                        + "\",\"question\":\"text\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID"));
        mvc.perform(report("{\"requestIds\":[\"req_1\"],\"answerHash\":\"XYZ\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void mapsUnknownRetrievalsTo422() throws Exception {
        given(answers.report(any(), any()))
                .willThrow(new LedgerException(LedgerException.Code.UNKNOWN_REQUEST, "Unknown retrievals"));

        mvc.perform(report("{\"requestIds\":[\"req_x\"],\"answerHash\":\"" + "f".repeat(64) + "\"}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void passesContentToTheServiceAndRevealsItWithAPurpose() throws Exception {
        given(answers.report(any(), argThat(r -> r.content() != null && "Q".equals(r.content().question()))))
                .willReturn(new AnswerReceipt("ans_1", "a.b.c", false, true));
        given(contents.reveal(any(), eq("ans_1"), eq("recall rec_1")))
                .willReturn(new AnswerContents.Revealed("ans_1", "Q", "A", "anna", "support-bot", "anna",
                        "customer-support", List.of("chk_1"), Instant.EPOCH, Instant.EPOCH));

        mvc.perform(report("{\"requestIds\":[\"req_1\"],\"answerHash\":\"" + "f".repeat(64)
                        + "\",\"question\":\"Q\",\"answer\":\"A\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentStored").value(true));
        mvc.perform(get("/api/knowledge/answers/ans_1/content").param("purpose", "recall rec_1")
                        .with(jwt().jwt(j -> j.subject("dana").claim("tenant_id", "acme"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value("Q"))
                .andExpect(jsonPath("$.purpose").value("customer-support"))
                .andExpect(jsonPath("$.userId").value("anna"));
    }
}
