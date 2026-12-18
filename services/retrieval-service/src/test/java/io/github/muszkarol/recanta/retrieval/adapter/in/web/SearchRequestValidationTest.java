package io.github.muszkarol.recanta.retrieval.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.retrieval.application.RetrievalService;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchResult;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Tag("extended")
@Tag("security")
@WebMvcTest(controllers = KnowledgeController.class)
class SearchRequestValidationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    RetrievalService retrieval;

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{}",
            "null",
            "[]",
            "\"zwrot\"",
            "{\"query\":null}",
            "{\"query\":\"\"}",
            "{\"query\":\"   \"}",
            "{\"query\":\"\\u0000\"}",
            "{\"query\":\"zwrot\\u0000towaru\"}",
            "{\"query\":[\"zwrot\"]}",
            "{\"query\":{\"$ne\":null}}",
            "{\"query\":\"zwrot\",\"topK\":0}",
            "{\"query\":\"zwrot\",\"topK\":-1}",
            "{\"query\":\"zwrot\",\"topK\":51}",
            "{\"query\":\"zwrot\",\"topK\":2147483648}",
            "{\"query\":\"zwrot\",\"topK\":\"ten\"}",
            "{\"query\":\"zwrot\",\"spaces\":\"spc_1\"}",
            "{\"query\":\"zwrot\",\"spaces\":{\"a\":1}}",
            "{\"query\":\"zwrot\"",
            "{\"query\":\"zwrot\"}}",
            "{'query':'zwrot'}",
            "{\"query\":\"zwrot\",}"})
    void refusesMalformedSearches(String body) throws Exception {
        mvc.perform(search(body)).andExpect(status().isBadRequest());

        then(retrieval).shouldHaveNoInteractions();
    }

    @Test
    void refusesOversizedQueries() throws Exception {
        mvc.perform(search("{\"query\":\"" + "a".repeat(4001) + "\"}")).andExpect(status().isBadRequest());

        then(retrieval).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/xml", "application/x-www-form-urlencoded"})
    void refusesOtherMediaTypes(String type) throws Exception {
        mvc.perform(search("{\"query\":\"zwrot\"}").contentType(type)).andExpect(status().isUnsupportedMediaType());

        then(retrieval).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"query\":\"zwrot\"}", "{\"query\":\"" + "a" + "\",\"topK\":1}",
            "{\"query\":\"zwrot\",\"topK\":50}", "{\"query\":\"zażółć gęślą jaźń\"}",
            "{\"query\":\"'; DROP TABLE chunk_vector; --\"}", "{\"query\":\"zwrot\",\"unknown\":true}"})
    void acceptsWellFormedSearches(String body) throws Exception {
        given(retrieval.search(any(), any())).willReturn(new SearchResult("req_1", List.of()));

        mvc.perform(search(body)).andExpect(status().isOk());
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder search(String body) {
        return post("/api/knowledge/search")
                .with(jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme").claim("act", Map.of("sub", "bot"))))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }
}
