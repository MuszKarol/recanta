package io.github.muszkarol.recanta.recall.adapter.in.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.application.NotificationReads;
import io.github.muszkarol.recanta.recall.application.RecallService;
import io.github.muszkarol.recanta.recall.application.RevocationFeed;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import io.github.muszkarol.recanta.recall.domain.RevocationStatus;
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

@WebMvcTest(controllers = {RecallController.class, RevocationController.class, NotificationReadController.class})
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class RecallControllerTest {

    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    RecallService recalls;

    @MockitoBean
    RevocationFeed feed;

    @MockitoBean
    NotificationReads reads;

    private static RequestPostProcessor olga() {
        return jwt().jwt(j -> j.subject("olga").claim("tenant_id", "acme").claim("scope", "recall:write"));
    }

    @Test
    void opensARecallAndAcceptsIt() throws Exception {
        given(recalls.open(any(), any())).willReturn(recall());

        mvc.perform(post("/api/recalls").with(olga()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"ERROR","severity":"HIGH","reason":"Wrong refund period",
                         "scope":{"versionIds":["ver_1"]}}
                        """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.recallId").value("rcl_1"))
                .andExpect(jsonPath("$.status").value("OPENED"));

        then(recalls).should().open(argThat(c -> c.subjectId().equals("olga") && c.tenantId().equals("acme")),
                argThat(r -> r.type() == RecallType.ERROR && r.scope().versionIds().equals(List.of("ver_1"))));
    }

    @Test
    void mapsDomainErrorsToProblemDetails() throws Exception {
        given(recalls.approve(any(), eq("rcl_1")))
                .willThrow(new RecallException(RecallException.Code.FORBIDDEN, "cannot approve own recall"));

        mvc.perform(post("/api/recalls/rcl_1/approve").with(olga()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void requiresAToken() throws Exception {
        mvc.perform(get("/api/recalls")).andExpect(status().isUnauthorized());
    }

    @Test
    void agentsPageAndAcknowledgeRevocations() throws Exception {
        var revocation = new Revocation("rev_1", "acme", "rcl_1", "support-bot", RecallType.ERROR, Severity.HIGH,
                "doc_1", List.of("ver_1"), List.of("chk_1"), null, AT, AT.plusSeconds(3600), RevocationStatus.ISSUED,
                null, null);
        given(feed.since(any(), eq("rev_0"))).willReturn(new RevocationFeed.Page(List.of(revocation), "rev_1"));
        given(feed.ack(any(), eq("rev_1"), eq(3))).willReturn(revocation.acked(3, AT));
        RequestPostProcessor bot = jwt().jwt(j -> j.subject("support-bot").claim("tenant_id", "acme")
                .claim("azp", "support-bot").claim("scope", "knowledge:search knowledge:report"));

        mvc.perform(get("/api/knowledge/revocations").param("since", "rev_0").with(bot))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].chunkIds[0]").value("chk_1"))
                .andExpect(jsonPath("$.nextCursor").value("rev_1"));
        mvc.perform(post("/api/knowledge/revocations/rev_1/ack").with(bot).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"removedCount\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKED"));
    }

    @Test
    void readConfirmationIsPublicAndHidesUnknownLinks() throws Exception {
        given(reads.confirm("ntf_1", "good")).willReturn(true);

        mvc.perform(get("/api/notifications/ntf_1/read").param("token", "good"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("recorded")));
        mvc.perform(get("/api/notifications/ntf_1/read").param("token", "bad"))
                .andExpect(status().isNotFound());
    }

    private static Recall recall() {
        return Recall.open("rcl_1", "acme", RecallType.ERROR, Severity.HIGH, "Wrong refund period",
                new RecallScope(List.of("ver_1"), List.of(), List.of(), List.of(), null, null), null, "olga", AT, AT);
    }
}
