package io.github.muszkarol.recanta.lineage.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.lineage.LineageException;
import io.github.muszkarol.recanta.lineage.impact.ExposureLevel;
import io.github.muszkarol.recanta.lineage.impact.ImpactReport;
import io.github.muszkarol.recanta.lineage.impact.ImpactScope;
import io.github.muszkarol.recanta.lineage.impact.ImpactService;
import io.github.muszkarol.recanta.lineage.impact.ImpactSummary;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ImpactController.class)
class ImpactControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ImpactService impact;

    private static ImpactReport report() {
        var summary = new ImpactSummary(2, 3, 1, 4, 2, 1, 5, 7, List.of("PESEL"),
                Map.of(ExposureLevel.RETRIEVED, 3L, ExposureLevel.CITED, 2L, ExposureLevel.DELIVERED, 1L,
                        ExposureLevel.PROPAGATED, 1L), 1, false);
        return new ImpactReport("imp_1", "acme", new ImpactScope("rcl_1", List.of("ver_1"), null, null, null, null,
                null, null), List.of(), summary, List.of(), Instant.parse("2026-11-23T09:10:00Z"), "steward-1",
                "a".repeat(64));
    }

    @Test
    void computesADryRun() throws Exception {
        given(impact.compute(any(), any())).willReturn(report());

        mvc.perform(post("/api/impact").with(jwt().jwt(j -> j.subject("steward-1").claim("tenant_id", "acme")
                        .claim("scope", "impact:compute")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recallId\":\"rcl_1\",\"versionIds\":[\"ver_1\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.impactId").value("imp_1"))
                .andExpect(jsonPath("$.summary.dataSubjects").value(7))
                .andExpect(jsonPath("$.summary.exposureCounts.CITED").value(2))
                .andExpect(jsonPath("$.hash").value("a".repeat(64)));
    }

    @Test
    void listsDataSubjectPseudonyms() throws Exception {
        given(impact.dataSubjects(any(), eq("imp_1"))).willReturn(List.of("tok_a", "tok_b"));

        mvc.perform(get("/api/impact/imp_1/data-subjects").with(jwt().jwt(j -> j.subject("svc")
                        .claim("tenant_id", "acme").claim("scope", "impact:subjects"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.impactId").value("imp_1"))
                .andExpect(jsonPath("$.tokens[1]").value("tok_b"));
    }

    @Test
    void mapsMissingScopeToForbidden() throws Exception {
        given(impact.get(any(), eq("imp_1"))).willThrow(
                new LineageException(LineageException.Code.FORBIDDEN, "Token lacks scope impact:read"));

        mvc.perform(get("/api/impact/imp_1").with(jwt().jwt(j -> j.subject("anna").claim("tenant_id", "acme"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
