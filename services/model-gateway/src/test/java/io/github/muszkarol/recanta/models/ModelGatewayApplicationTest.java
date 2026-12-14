package io.github.muszkarol.recanta.models;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.models.adapter.client.StubModelServer;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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

/** End to end over HTTP: a Restricted request never produces traffic to the external model server. */
@SpringBootTest(properties = {"spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.test/realms/recanta",
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
@AutoConfigureMockMvc
class ModelGatewayApplicationTest {

    static final String CHAT = "{\"choices\":[{\"message\":{\"content\":\"%s\"}}]}";
    static final StubModelServer EXTERNAL = new StubModelServer(Map.of("/v1/chat/completions",
            CHAT.formatted("external")));
    static final StubModelServer LOCAL = new StubModelServer(Map.of("/v1/chat/completions", CHAT.formatted("local"),
            "/api/embed", "{\"embeddings\":[[0.6,0.8]]}"));

    @DynamicPropertySource
    static void catalog(DynamicPropertyRegistry r) {
        r.add("recanta.models.local-hosts", () -> "127.0.0.1");
        model(r, 0, "external-chat", "CHAT", "EXTERNAL", "OPENAI", EXTERNAL.url() + "/v1");
        r.add("recanta.models.catalog[0].max-classification", () -> "RESTRICTED");
        model(r, 1, "bielik", "CHAT", "LOCAL", "OPENAI", LOCAL.url() + "/v1");
        model(r, 2, "bge-m3", "EMBEDDING", "LOCAL", "OLLAMA", LOCAL.url());
    }

    static void model(DynamicPropertyRegistry r, int i, String id, String kind, String hosting, String protocol,
            String url) {
        String p = "recanta.models.catalog[" + i + "].";
        r.add(p + "id", () -> id);
        r.add(p + "kind", () -> kind);
        r.add(p + "hosting", () -> hosting);
        r.add(p + "protocol", () -> protocol);
        r.add(p + "base-url", () -> url);
    }

    @AfterAll
    static void stop() {
        EXTERNAL.close();
        LOCAL.close();
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @BeforeEach
    void reset() {
        EXTERNAL.received.clear();
        LOCAL.received.clear();
    }

    static RequestPostProcessor service() {
        return jwt().jwt(j -> j.subject("svc").claim("tenant_id", "acme").claim("azp", "retrieval-service")
                .claim("scope", "models:invoke"));
    }

    static String chat(String model, String classification) {
        return "{" + (model == null ? "" : "\"model\":\"" + model + "\",") + "\"classification\":\""
                + classification + "\",\"messages\":[{\"role\":\"user\",\"content\":\"PESEL 85010112345\"}]}";
    }

    @Test
    void restrictedChatNeverReachesTheExternalServer() throws Exception {
        mvc.perform(post("/api/models/chat").with(service()).contentType(MediaType.APPLICATION_JSON)
                        .content(chat("external-chat", "RESTRICTED")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MODEL_NOT_ALLOWED"));
        mvc.perform(post("/api/models/chat").with(service()).contentType(MediaType.APPLICATION_JSON)
                        .content(chat(null, "RESTRICTED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("bielik"))
                .andExpect(jsonPath("$.content").value("local"));

        assertThat(EXTERNAL.received).isEmpty();
        assertThat(LOCAL.received).hasSize(1);
    }

    @Test
    void publicChatMayUseThePreferredExternalModel() throws Exception {
        mvc.perform(post("/api/models/chat").with(service()).contentType(MediaType.APPLICATION_JSON)
                        .content(chat(null, "PUBLIC")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("external-chat"));
        assertThat(EXTERNAL.received).hasSize(1);
    }

    @Test
    void listsModelsWithEffectiveLimits() throws Exception {
        mvc.perform(get("/api/models").with(service()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].maxClassification").value("INTERNAL"))
                .andExpect(jsonPath("$[0].baseUrl").doesNotExist());
    }

    @Test
    void embedsOverHttp() throws Exception {
        mvc.perform(post("/api/models/embeddings").with(service()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"model\":\"bge-m3\",\"classification\":\"RESTRICTED\",\"inputs\":[\"x\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dimensions").value(2))
                .andExpect(jsonPath("$.vectors[0][1]").value(0.8));
    }

    @Test
    void requiresATokenWithTheScope() throws Exception {
        mvc.perform(get("/api/models")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/models").with(jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme"))))
                .andExpect(status().isForbidden());
    }
}
