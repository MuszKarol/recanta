package io.github.muszkarol.recanta.recall.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.commons.testing.OpenApiContract;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.application.NotificationReads;
import io.github.muszkarol.recanta.recall.application.RecallService;
import io.github.muszkarol.recanta.recall.application.RevocationFeed;
import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import io.github.muszkarol.recanta.recall.domain.RevocationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Provider side of the Knowledge API contract: what recall-service really sends must match the published spec. */
@Tag("extended")
@WebMvcTest(controllers = {RecallController.class, RevocationController.class, NotificationReadController.class})
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class KnowledgeApiContractTest {

    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");
    private static final OpenApiContract CONTRACT = OpenApiContract.knowledgeApi();

    @Autowired
    MockMvc mvc;

    @MockitoBean
    RecallService recalls;

    @MockitoBean
    RevocationFeed feed;

    @MockitoBean
    NotificationReads reads;

    private static RequestPostProcessor steward() {
        return jwt().jwt(j -> j.subject("olga").claim("tenant_id", "acme").claim("scope", "recall:write recall:read"));
    }

    private static RequestPostProcessor agent() {
        return jwt().jwt(j -> j.subject("support-bot").claim("tenant_id", "acme").claim("azp", "support-bot")
                .claim("scope", "knowledge:search knowledge:report"));
    }

    private static Revocation revocation() {
        return new Revocation("rev_1", "acme", "rcl_1", "support-bot", RecallType.ERROR, Severity.HIGH, "doc_1",
                List.of("ver_1"), List.of("chk_1"), "ver_2", AT, AT.plusSeconds(3600), RevocationStatus.ISSUED, null,
                null);
    }

    @Test
    void openRecall() throws Exception {
        given(recalls.open(any(), any())).willReturn(Recall.open("rcl_1", "acme", RecallType.LEAK, Severity.CRITICAL,
                "Customer list in the FAQ", new RecallScope(List.of("ver_1"), List.of(), List.of(), List.of(), null,
                        null), null, "olga", AT, AT));

        CONTRACT.assertExchange(mvc.perform(post("/api/recalls").with(steward())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"LEAK","severity":"CRITICAL","reason":"Customer list in the FAQ",
                         "scope":{"versionIds":["ver_1"]}}
                        """)).andReturn());
    }

    @Test
    void recallImpact() throws Exception {
        given(recalls.impact(any(), eq("rcl_1"))).willReturn(new ImpactClient.Impact("imp_1", "ab".repeat(32),
                List.of(new ImpactClient.Target("spc_1", "doc_1", "ver_1", List.of("chk_1"), 0, List.of())),
                new ImpactClient.Summary(2, 5, 0, 12, 4, 0, 30, 1, List.of("EMAIL"),
                        Map.of("RETRIEVED", 6L, "CITED", 4L), 0, false), AT));

        CONTRACT.assertExchange(mvc.perform(get("/api/recalls/rcl_1/impact").with(steward())).andReturn());
    }

    @Test
    void listRevocations() throws Exception {
        given(feed.since(any(), eq("rev_0"))).willReturn(new RevocationFeed.Page(List.of(revocation()), "rev_1"));

        CONTRACT.assertExchange(mvc.perform(get("/api/knowledge/revocations").param("since", "rev_0").with(agent()))
                .andReturn());
    }

    @Test
    void ackRevocation() throws Exception {
        given(feed.ack(any(), eq("rev_1"), anyInt())).willReturn(revocation().acked(3, AT));

        CONTRACT.assertExchange(mvc.perform(post("/api/knowledge/revocations/rev_1/ack").with(agent())
                .contentType(MediaType.APPLICATION_JSON).content("{\"removedCount\":3}")).andReturn());
    }
}
