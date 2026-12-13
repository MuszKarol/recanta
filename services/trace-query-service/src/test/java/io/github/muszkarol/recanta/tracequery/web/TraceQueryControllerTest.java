package io.github.muszkarol.recanta.tracequery.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.tracequery.TraceQueryException;
import io.github.muszkarol.recanta.tracequery.usage.TraceQueries;
import io.github.muszkarol.recanta.tracequery.usage.UsageStats;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = TraceQueryController.class)
class TraceQueryControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    TraceQueries queries;

    @Test
    void returnsStatsForThePeriodAsked() throws Exception {
        Instant from = Instant.parse("2026-11-01T00:00:00Z");
        Instant to = Instant.parse("2026-11-08T00:00:00Z");
        given(queries.stats(any(), eq(from), eq(to))).willReturn(new UsageStats(from, to, Map.of("RETRIEVED", 3L),
                List.of(new UsageStats.AgentUsage("support-bot", 2, 3, 1)), List.of()));

        mvc.perform(get("/api/trace/stats").param("from", from.toString()).param("to", to.toString())
                        .with(jwt().jwt(j -> j.subject("dana").claim("tenant_id", "acme"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.byType.RETRIEVED").value(3))
                .andExpect(jsonPath("$.agents[0].agentId").value("support-bot"));
    }

    @Test
    void mapsRefusalsToProblems() throws Exception {
        given(queries.agentUsage(any(), eq("support-bot")))
                .willThrow(new TraceQueryException(TraceQueryException.Code.FORBIDDEN, "Token lacks scope"));

        mvc.perform(get("/api/trace/agents/support-bot/usage")
                        .with(jwt().jwt(j -> j.subject("eve").claim("tenant_id", "acme"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
