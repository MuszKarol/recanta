package io.github.muszkarol.recanta.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.test/realms/recanta")
@AutoConfigureMockMvc
class KnowledgeApiTest {

    static final Backends RETRIEVAL = new Backends();
    static final Backends LEDGER = new Backends();

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @DynamicPropertySource
    static void backends(DynamicPropertyRegistry registry) {
        registry.add("recanta.knowledge.retrieval-url", RETRIEVAL::url);
        registry.add("recanta.knowledge.ledger-url", LEDGER::url);
        registry.add("recanta.knowledge.recall-url", () -> "http://localhost:1");
    }

    @AfterAll
    static void stop() {
        RETRIEVAL.close();
        LEDGER.close();
    }

    private static RequestPostProcessor agent() {
        return jwt().jwt(j -> j.tokenValue("agent-token").subject("anna").claim("tenant_id", "acme"));
    }

    @Test
    void relaysTheCallersOwnTokenAndMarksTheChannel() throws Exception {
        RETRIEVAL.answer(200, "application/json", "{\"requestId\":\"req_1\",\"results\":[]}");

        mvc.perform(post("/api/knowledge/search").with(agent()).header("Recanta-Model", "bielik-11b")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"query\":\"returns\",\"topK\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("req_1"))
                .andExpect(header().doesNotExist("X-Internal"));

        Backends.Received received = RETRIEVAL.last();
        assertThat(received.uri()).isEqualTo("/api/knowledge/search");
        assertThat(received.body()).isEqualTo("{\"query\":\"returns\",\"topK\":3}");
        assertThat(received.headers().getFirst("Authorization")).isEqualTo("Bearer agent-token");
        assertThat(received.headers().getFirst("Recanta-Channel")).isEqualTo("REST");
        assertThat(received.headers().getFirst("Recanta-Tool")).isEqualTo("search");
        assertThat(received.headers().getFirst("Recanta-Model")).isEqualTo("bielik-11b");
    }

    @Test
    void passesRefusalsThroughUnchanged() throws Exception {
        String problem = "{\"status\":422,\"code\":\"UNKNOWN_REQUEST\",\"detail\":\"Unknown retrievals: [req_x]\"}";
        LEDGER.answer(422, "application/problem+json", problem);

        mvc.perform(post("/api/knowledge/answers").with(agent()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestIds\":[\"req_x\"],\"answerHash\":\"" + "a".repeat(64) + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(content().json(problem));
    }

    @Test
    void encodesPathsAndKeepsOptionalQueries() throws Exception {
        RETRIEVAL.answer(200, "application/json", "{}");

        mvc.perform(get("/api/knowledge/documents/doc 1").param("version", "ver_2").with(agent()))
                .andExpect(status().isOk());
        assertThat(RETRIEVAL.last().uri()).isEqualTo("/api/knowledge/documents/doc%201?version=ver_2");
        assertThat(RETRIEVAL.last().headers().getFirst("Recanta-Tool")).isEqualTo("get_document");

        mvc.perform(get("/api/knowledge/spaces").with(agent())).andExpect(status().isOk());
        assertThat(RETRIEVAL.last().uri()).isEqualTo("/api/knowledge/spaces");
    }

    @Test
    void refusesUnsupportedVersionsAndUnknownOperations() throws Exception {
        mvc.perform(get("/api/knowledge/spaces").header("API-Version", "2").with(agent()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType("application/problem+json"));
        mvc.perform(get("/api/knowledge/spaces").header("API-Version", "1").with(agent()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/knowledge/answers/ans_1").with(agent()))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/api/knowledge/spaces")).andExpect(status().isUnauthorized());
    }

    @Test
    void reportsAnUnreachableServiceAsUnavailable() throws Exception {
        mvc.perform(get("/api/knowledge/revocations").with(agent()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.reason").value("UPSTREAM_UNAVAILABLE"));
    }
}
