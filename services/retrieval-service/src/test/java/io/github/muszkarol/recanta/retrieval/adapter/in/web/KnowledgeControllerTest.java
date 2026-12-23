package io.github.muszkarol.recanta.retrieval.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.ArgumentMatchers.argThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.retrieval.application.RetrievalService;
import io.github.muszkarol.recanta.retrieval.application.port.in.ChunkResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchResult;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(controllers = KnowledgeController.class)
class KnowledgeControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    RetrievalService retrieval;

    private static MockHttpServletRequestBuilder search(String body) {
        return post("/api/knowledge/search")
                .with(jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme").claim("purpose", "customer-support")
                        .claim("act", java.util.Map.of("sub", "support-bot"))))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void returnsResultsWithRequestId() throws Exception {
        given(retrieval.search(any(), any())).willReturn(new SearchResult("req_1", List.of(new ChunkResult(
                "Zwrot w ciągu 30 dni.", new ChunkResult.Citation("doc_1", "ver_1", "chk_1_000", "spc_1", "Zwroty",
                        "https://recanta.test/documents/doc_1?version=ver_1"), 0.03, 1))));

        mvc.perform(search("{\"query\":\"zwrot\"}").header("Recanta-Channel", "MCP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("req_1"))
                .andExpect(jsonPath("$.results[0].citation.chunkId").value("chk_1_000"));
    }

    @Test
    void prefersTheTokenModelClaimOverTheHeader() throws Exception {
        given(retrieval.search(any(), any())).willReturn(new SearchResult("req_1", List.of()));

        mvc.perform(post("/api/knowledge/search")
                        .with(jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme").claim("model", "bielik-11b")))
                        .header("Recanta-Model", "gpt-5").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"zwrot\"}"))
                .andExpect(status().isOk());

        then(retrieval).should().search(any(), argThat(q -> "bielik-11b".equals(q.modelId())));
    }

    @Test
    void mapsDenialToForbiddenWithReason() throws Exception {
        given(retrieval.search(any(), any())).willThrow(new RetrievalDenied(DenialReason.NO_GRANT, "no grant"));

        mvc.perform(search("{\"query\":\"zwrot\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reason").value("NO_GRANT"));
    }

    @Test
    void mapsMissingTraceToServiceUnavailable() throws Exception {
        given(retrieval.search(any(), any()))
                .willThrow(new RetrievalDenied(DenialReason.TRACE_UNAVAILABLE, "no trace, no answer"));

        mvc.perform(search("{\"query\":\"zwrot\"}")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void validatesQuery() throws Exception {
        mvc.perform(search("{\"query\":\"\",\"topK\":500}")).andExpect(status().isBadRequest());
    }
}
