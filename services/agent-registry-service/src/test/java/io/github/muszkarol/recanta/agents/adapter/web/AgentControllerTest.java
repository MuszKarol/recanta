package io.github.muszkarol.recanta.agents.adapter.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.agents.application.AgentService;
import io.github.muszkarol.recanta.agents.domain.Agent;
import io.github.muszkarol.recanta.agents.domain.AgentException;
import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = AgentController.class)
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class AgentControllerTest {

    static final Agent BOT = Agent.register("acme", "support-bot", "Support bot", "anna", List.of("support"), null,
            Instant.parse("2026-12-01T10:00:00Z"));

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AgentService agents;

    static RequestPostProcessor anna() {
        return jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme").claim("scope", "agents:write"));
    }

    @Test
    void registersAnAgent() throws Exception {
        given(agents.register(any(), argThat(r -> r.agentId().equals("support-bot")))).willReturn(BOT);

        mvc.perform(post("/api/agents").with(anna()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"agentId":"support-bot","name":"Support bot","purposes":["support"]}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.ownerId").value("anna"));
    }

    @Test
    void agentsReadTheirOwnRegistration() throws Exception {
        given(agents.get(argThat(c -> c.agentId().equals("support-bot")), eq("support-bot"))).willReturn(BOT);

        mvc.perform(get("/api/agents/me").with(jwt().jwt(j -> j.subject("svc-1").claim("tenant_id", "acme")
                        .claim("azp", "support-bot"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agentId").value("support-bot"));
    }

    @Test
    void domainErrorsBecomeProblems() throws Exception {
        given(agents.changeStatus(any(), eq("ghost"), any(), any())).willThrow(AgentException.notFound("ghost"));

        mvc.perform(post("/api/agents/ghost/suspend").with(anna()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"test\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void requiresAToken() throws Exception {
        mvc.perform(get("/api/agents")).andExpect(status().isUnauthorized());
    }
}
