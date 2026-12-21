package io.github.muszkarol.recanta.retrieval.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.muszkarol.recanta.commons.testing.OpenApiContract;
import io.github.muszkarol.recanta.retrieval.application.RetrievalService;
import io.github.muszkarol.recanta.retrieval.application.port.in.ChunkResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.DocumentView;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.SpaceView;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Provider side of the Knowledge API contract for search, documents and spaces. */
@Tag("extended")
@WebMvcTest(controllers = KnowledgeController.class)
class KnowledgeApiContractTest {

    private static final OpenApiContract CONTRACT = OpenApiContract.knowledgeApi();

    @Autowired
    MockMvc mvc;

    @MockitoBean
    RetrievalService retrieval;

    private static RequestPostProcessor agent() {
        return jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme").claim("purpose", "customer-support")
                .claim("act", Map.of("sub", "support-bot")));
    }

    private static ChunkResult chunk() {
        return new ChunkResult("Refunds within 30 days.", new ChunkResult.Citation("doc_1", "ver_1", "chk_1_000",
                "spc_1", "Refunds", "https://recanta.test/documents/doc_1?version=ver_1"), 0.03, 1);
    }

    private void search(String body) throws Exception {
        CONTRACT.assertExchange(mvc.perform(post("/api/knowledge/search").with(agent())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn());
    }

    @Test
    void searchFindsChunks() throws Exception {
        given(retrieval.search(any(), any())).willReturn(new SearchResult("req_1", List.of(chunk())));
        search("{\"query\":\"refund\",\"spaces\":[\"spc_1\"],\"tags\":[\"faq\"],\"topK\":5}");
    }

    @Test
    void searchDenied() throws Exception {
        given(retrieval.search(any(), any())).willThrow(new RetrievalDenied(DenialReason.NO_GRANT, "no grant"));
        search("{\"query\":\"refund\"}");
    }

    @Test
    void searchWithoutTrace() throws Exception {
        given(retrieval.search(any(), any()))
                .willThrow(new RetrievalDenied(DenialReason.TRACE_UNAVAILABLE, "no trace, no answer"));
        search("{\"query\":\"refund\"}");
    }

    @Test
    void getDocument() throws Exception {
        given(retrieval.document(any(), eq("doc_1"), isNull(), any())).willReturn(new DocumentView("doc_1", "ver_1",
                "spc_1", "Refunds", "Refunds within 30 days.", 1, "https://recanta.test/documents/doc_1", "req_2"));

        CONTRACT.assertExchange(mvc.perform(get("/api/knowledge/documents/doc_1").with(agent())).andReturn());
    }

    @Test
    void listSpaces() throws Exception {
        given(retrieval.spaces(any(), any())).willReturn(List.of(new SpaceView("spc_1", 2)));

        CONTRACT.assertExchange(mvc.perform(get("/api/knowledge/spaces").with(agent())).andReturn());
    }
}
