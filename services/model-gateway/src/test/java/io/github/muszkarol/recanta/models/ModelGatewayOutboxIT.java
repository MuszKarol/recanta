package io.github.muszkarol.recanta.models;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.models.adapter.client.StubModelServer;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Audit events about model use are written to the outbox, so they reach audit-service. */
@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {"spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.test/realms/recanta",
        "recanta.outbox.relay-enabled=false"})
@AutoConfigureMockMvc
class ModelGatewayOutboxIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static final StubModelServer EXTERNAL = new StubModelServer(Map.of("/v1/chat/completions",
            "{\"choices\":[{\"message\":{\"content\":\"external\"}}]}"));

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("recanta.models.local-hosts", () -> "ollama.test");
        String p = "recanta.models.catalog[0].";
        r.add(p + "id", () -> "external-chat");
        r.add(p + "kind", () -> "CHAT");
        r.add(p + "hosting", () -> "EXTERNAL");
        r.add(p + "protocol", () -> "OPENAI");
        r.add(p + "base-url", () -> EXTERNAL.url() + "/v1");
    }

    @AfterAll
    static void stop() {
        EXTERNAL.close();
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    static String chat(String classification) {
        return "{\"classification\":\"" + classification + "\",\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}";
    }

    @Test
    void externalCallsAndDenialsAreAuditedThroughTheOutbox() throws Exception {
        var service = jwt().jwt(j -> j.subject("svc").claim("tenant_id", "acme").claim("azp", "retrieval-service")
                .claim("scope", "models:invoke"));
        mvc.perform(post("/api/models/chat").with(service).contentType(MediaType.APPLICATION_JSON)
                .content(chat("PUBLIC"))).andExpect(status().isOk());
        mvc.perform(post("/api/models/chat").with(service).contentType(MediaType.APPLICATION_JSON)
                .content(chat("RESTRICTED"))).andExpect(status().isForbidden());

        List<String> payloads = jdbc.sql("SELECT payload FROM outbox_event WHERE topic = :topic ORDER BY id")
                .param("topic", Topics.AUDIT).query(String.class).list();
        assertThat(payloads).hasSize(2);
        assertThat(payloads.get(0)).contains("\"model.external_call\"", "\"external-chat\"", "\"model-gateway\"");
        assertThat(payloads.get(1)).contains("\"model.denied\"", "\"DENY\"", "\"RESTRICTED\"");
    }
}
