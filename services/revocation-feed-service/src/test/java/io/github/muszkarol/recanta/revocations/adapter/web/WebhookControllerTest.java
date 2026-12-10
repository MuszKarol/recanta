package io.github.muszkarol.recanta.revocations.adapter.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.revocations.application.DeliveryQueries;
import io.github.muszkarol.recanta.revocations.application.WebhookSecrets;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import io.github.muszkarol.recanta.revocations.domain.FeedException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = WebhookController.class)
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class WebhookControllerTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    WebhookSecrets secrets;

    @MockitoBean
    DeliveryQueries deliveries;

    static RequestPostProcessor anna() {
        return jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme").claim("scope", "agents:write"));
    }

    @Test
    void issuesASecretWithoutCaching() throws Exception {
        given(secrets.rotate(any(), eq("support-bot"))).willReturn(
                new WebhookSecrets.IssuedSecret("support-bot", "whsec_x", T0, T0.plusSeconds(86400)));

        mvc.perform(post("/api/agents/support-bot/webhook/secret").with(anna()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.secret").value("whsec_x"));
    }

    @Test
    void listsDeliveriesWithoutPayloads() throws Exception {
        given(deliveries.recent(any(), eq("support-bot"))).willReturn(List.of(new Delivery("whd_1", "acme", "rev_1",
                "support-bot", URI.create("https://bot.example.com/hook"), "{\"secret\":1}", DeliveryStatus.PENDING,
                2, T0, "HTTP 503", 503, T0, null)));

        mvc.perform(get("/api/agents/support-bot/webhook/deliveries").with(anna()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].lastStatusCode").value(503))
                .andExpect(jsonPath("$[0].payload").doesNotExist());
    }

    @Test
    void domainErrorsBecomeProblems() throws Exception {
        given(secrets.rotate(any(), eq("ghost")))
                .willThrow(new FeedException(FeedException.Code.NOT_FOUND, "Unknown agent ghost"));

        mvc.perform(post("/api/agents/ghost/webhook/secret").with(anna()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void requiresAToken() throws Exception {
        mvc.perform(get("/api/agents/support-bot/webhook/deliveries")).andExpect(status().isUnauthorized());
    }
}
