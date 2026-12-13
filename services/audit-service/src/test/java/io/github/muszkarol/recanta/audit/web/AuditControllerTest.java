package io.github.muszkarol.recanta.audit.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.audit.log.AuditEntry;
import io.github.muszkarol.recanta.audit.log.ChainedEntry;
import io.github.muszkarol.recanta.audit.query.AuditAccessException;
import io.github.muszkarol.recanta.audit.query.AuditFilter;
import io.github.muszkarol.recanta.audit.query.AuditQueries;
import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = AuditController.class)
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class AuditControllerTest {

    static final Instant T0 = Instant.parse("2026-12-11T09:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AuditQueries queries;

    static RequestPostProcessor auditor() {
        return jwt().jwt(j -> j.subject("adam").claim("tenant_id", "acme").claim("scope", "audit:read"));
    }

    static ChainedEntry row(long seq) {
        return new ChainedEntry(new AuditEntry("acme", "evt_" + seq, T0, "grant-service", "USER", "anna",
                "grant.approved", "grant", "grt_1", "APPROVED", null, Map.of("agentId", "support-bot")), seq, T0,
                "0".repeat(64), "a".repeat(64));
    }

    @Test
    void needsAToken() throws Exception {
        mvc.perform(get("/api/audit/events")).andExpect(status().isUnauthorized());
    }

    @Test
    void returnsAPageWithTheCursorForTheNextOne() throws Exception {
        given(queries.search(any(), eq(new AuditFilter(null, "grant.", null, null, null, null, null, null)), eq(2)))
                .willReturn(List.of(row(9), row(7)));

        mvc.perform(get("/api/audit/events").param("action", "grant.").param("limit", "2").with(auditor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[0].seq").value(9))
                .andExpect(jsonPath("$.entries[0].attributes.agentId").value("support-bot"))
                .andExpect(jsonPath("$.nextBeforeSeq").value(7));
    }

    @Test
    void refusesWithoutTheReadScope() throws Exception {
        given(queries.verify(any())).willThrow(new AuditAccessException("Token lacks scope audit:read"));

        mvc.perform(get("/api/audit/verify").with(auditor())).andExpect(status().isForbidden());
    }
}
