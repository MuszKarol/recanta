package io.github.muszkarol.recanta.catalog.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.catalog.application.CatalogService;
import io.github.muszkarol.recanta.catalog.domain.CatalogException;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewPolicy;
import io.github.muszkarol.recanta.commons.context.Classification;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = SpaceController.class)
class SpaceControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CatalogService catalog;

    private static final KnowledgeSpace SPACE = new KnowledgeSpace("spc_1", "acme", "Product docs", "owner-1",
            Classification.INTERNAL, "pseudonymize", "recursive-800", "bge-m3", 365, ReviewPolicy.strict(), false,
            Instant.parse("2026-11-23T09:00:00Z"));

    @Test
    void rejectsAnonymousCaller() throws Exception {
        mvc.perform(get("/api/spaces")).andExpect(status().isUnauthorized());
    }

    @Test
    void createsSpaceForCallerTenant() throws Exception {
        given(catalog.createSpace(any(), any())).willReturn(SPACE);

        mvc.perform(post("/api/spaces")
                        .with(jwt().jwt(j -> j.subject("owner-1").claim("tenant_id", "acme")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Product docs","defaultClassification":"INTERNAL","retentionDays":365,
                                 "reviewRequired":true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("spc_1"));
    }

    @Test
    void validatesRequestBody() throws Exception {
        mvc.perform(post("/api/spaces")
                        .with(jwt().jwt(j -> j.subject("owner-1").claim("tenant_id", "acme")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"defaultClassification\":\"INTERNAL\",\"retentionDays\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnknownChunkingStrategy() throws Exception {
        mvc.perform(post("/api/spaces")
                        .with(jwt().jwt(j -> j.subject("owner-1").claim("tenant_id", "acme")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Product docs","defaultClassification":"INTERNAL","retentionDays":365,
                                 "reviewRequired":true,"chunkingStrategy":"recursive-lots"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("chunkingStrategy"));
    }

    @Test
    void mapsForbiddenDomainErrorTo403() throws Exception {
        given(catalog.space(any(), eq("spc_1"))).willThrow(CatalogException.forbidden("Role viewer required"));

        mvc.perform(get("/api/spaces/spc_1").with(jwt().jwt(j -> j.subject("u2").claim("tenant_id", "acme"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
