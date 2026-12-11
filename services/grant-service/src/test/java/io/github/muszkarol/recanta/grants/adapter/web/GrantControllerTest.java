package io.github.muszkarol.recanta.grants.adapter.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.grants.application.Grants;
import io.github.muszkarol.recanta.grants.domain.Anonymization;
import io.github.muszkarol.recanta.grants.domain.Grant;
import io.github.muszkarol.recanta.grants.domain.GrantException;
import io.github.muszkarol.recanta.grants.domain.GrantStatus;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = GrantController.class)
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class GrantControllerTest {

    static final Instant T0 = Instant.parse("2026-12-11T09:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    Grants grants;

    static RequestPostProcessor steward() {
        return jwt().jwt(j -> j.subject("steward-1").claim("tenant_id", "acme"));
    }

    static Grant grant() {
        return Grant.request("grt_1", "acme", "support-bot", Set.of("spc_docs"), Set.of("customer-support"), 1,
                Anonymization.MASKED, Set.of(), 8, Instant.parse("2027-12-11T09:00:00Z"), "steward-1", T0);
    }

    @Test
    void needsAToken() throws Exception {
        mvc.perform(get("/api/grants")).andExpect(status().isUnauthorized());
    }

    @Test
    void listsTheReviewQueue() throws Exception {
        given(grants.list(any(), eq(null), eq(GrantStatus.PENDING), eq(50))).willReturn(List.of(grant()));

        mvc.perform(get("/api/grants").param("status", "PENDING").with(steward()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("grt_1"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void validatesARequestAndMapsDomainErrors() throws Exception {
        mvc.perform(post("/api/grants").with(steward()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"agentId":"support-bot","spaceIds":[],"purposes":["p"],"maxLevel":4,
                         "anonymization":"MASKED","maxChunks":8,"expiresAt":"2027-12-11T09:00:00Z"}
                        """))
                .andExpect(status().isBadRequest());

        given(grants.approve(any(), eq("grt_1"))).willThrow(new GrantException(GrantException.Code.FORBIDDEN,
                "The requester cannot approve their own grant"));
        mvc.perform(post("/api/grants/grt_1/approve").with(steward()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void renewsWithANewExpiry() throws Exception {
        given(grants.renew(any(), eq("grt_1"), eq(Instant.parse("2030-01-01T00:00:00Z")))).willReturn(grant());

        mvc.perform(post("/api/grants/grt_1/renew").with(steward()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expiresAt\":\"2030-01-01T00:00:00Z\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("grt_1"));
    }
}
