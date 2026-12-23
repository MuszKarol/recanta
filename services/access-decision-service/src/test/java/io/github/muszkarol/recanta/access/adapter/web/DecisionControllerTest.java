package io.github.muszkarol.recanta.access.adapter.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.access.application.AccessDecisions.Subject;
import io.github.muszkarol.recanta.access.application.AccessDecisions;
import io.github.muszkarol.recanta.access.application.port.PolicyEngine.PolicyUnavailableException;
import io.github.muszkarol.recanta.access.domain.Decision;
import io.github.muszkarol.recanta.access.domain.DenialReason;
import io.github.muszkarol.recanta.access.domain.Explanation;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.SpaceDecision;
import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {DecisionController.class, ExplainController.class})
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class DecisionControllerTest {

    static final String BODY = """
            {"caller":{"tenantId":"acme","subjectId":"anna","actorId":"support-bot","purpose":"customer-support"},
             "model":{"name":"bielik-11b","hosting":"local"},"requestedSpaceIds":["spc_docs"]}
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccessDecisions decisions;

    @Test
    void decidesForAServiceWithTheScope() throws Exception {
        given(decisions.decide(eq(new Subject("acme", "anna", "support-bot", null, "customer-support")),
                eq(ModelUse.of("bielik-11b", "local")), eq(List.of("spc_docs"))))
                .willReturn(new Decision(List.of(new SpaceDecision("spc_docs", 2, "grt_1", "MASKED", 8)), null));

        mvc.perform(post("/internal/access/decide").with(jwt().jwt(j -> j.claim("scope", "access:decide")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(true))
                .andExpect(jsonPath("$.maxLevel").value(2))
                .andExpect(jsonPath("$.allowedSpaceIds[0]").value("spc_docs"))
                .andExpect(jsonPath("$.spaces[0].grantId").value("grt_1"));
    }

    @Test
    void refusesTokensWithoutTheScopeAndReportsAMissingPolicy() throws Exception {
        mvc.perform(post("/internal/access/decide").with(jwt().jwt(j -> j.claim("scope", "knowledge:search")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());

        given(decisions.decide(any(), any(), any())).willThrow(new PolicyUnavailableException("down", null));
        mvc.perform(post("/internal/access/decide").with(jwt().jwt(j -> j.claim("scope", "access:decide")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void simulatesWithItsOwnScopeAndAReason() throws Exception {
        String body = BODY.replace("\"requestedSpaceIds\":[\"spc_docs\"]",
                "\"requestedSpaceIds\":[\"spc_docs\"],\"reason\":\"remediation rem_1\"");
        given(decisions.simulate(any(), eq(new Subject("acme", "anna", "support-bot", null, "customer-support")),
                eq(ModelUse.of("bielik-11b", "local")), eq(List.of("spc_docs")), eq("remediation rem_1")))
                .willReturn(new Decision(List.of(new SpaceDecision("spc_docs", 2, "grt_1", "MASKED", 8)), null));

        mvc.perform(post("/internal/access/simulate").with(jwt().jwt(j -> j.claim("scope", "access:decide")
                                .claim("tenant_id", "acme")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post("/internal/access/simulate").with(jwt().jwt(j -> j.claim("scope", "access:simulate")
                                .claim("tenant_id", "acme")))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/internal/access/simulate").with(jwt().jwt(j -> j.claim("scope", "access:simulate")
                                .claim("tenant_id", "acme")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedSpaceIds[0]").value("spc_docs"));
    }

    @Test
    void explainsToAPersonAsTheAgentActingForAUser() throws Exception {
        given(decisions.explainFor(any(), eq(new Subject("acme", "anna", "support-bot", null, "customer-support")),
                eq("doc_1"), eq(null), eq(ModelUse.of(null, "external"))))
                .willReturn(new Explanation(false, DenialReason.ABOVE_MAX_LEVEL, "spc_docs", 1, 2,
                        List.of("agent:support-bot consumer space:spc_docs"), List.of(), "max_level 1"));

        mvc.perform(get("/api/access/explain").param("agentId", "support-bot").param("userId", "anna")
                        .param("documentId", "doc_1").param("purpose", "customer-support")
                        .with(jwt().jwt(j -> j.subject("stella").claim("tenant_id", "acme"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.denialReason").value("ABOVE_MAX_LEVEL"))
                .andExpect(jsonPath("$.documentClassification").value(2));
    }
}
