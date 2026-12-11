package io.github.muszkarol.recanta.reviews.adapter.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.reviews.application.QueueEntry;
import io.github.muszkarol.recanta.reviews.application.Reviews;
import io.github.muszkarol.recanta.reviews.domain.ReviewException;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewKind;
import io.github.muszkarol.recanta.reviews.domain.ReviewRequest;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import io.github.muszkarol.recanta.reviews.domain.ReviewerRole;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = ReviewController.class)
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class ReviewControllerTest {

    static final Instant T0 = Instant.parse("2026-12-11T09:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    Reviews reviews;

    static RequestPostProcessor steward() {
        return jwt().jwt(j -> j.subject("steward-2").claim("tenant_id", "acme"));
    }

    static QueueEntry entry() {
        ReviewItem item = ReviewItem.open("rev_1", new ReviewRequest("acme", ReviewKind.DOCUMENT_VERSION, "rvw_1",
                "Refund policy v3", List.of("spc_docs"), "steward-1", 1,
                List.of(new ReviewerRole("STEWARD", "steward", null)), Map.of("documentId", "doc_1"), T0, null), T0);
        return new QueueEntry(item, List.of("STEWARD"), true, false);
    }

    @Test
    void needsAToken() throws Exception {
        mvc.perform(get("/api/reviews")).andExpect(status().isUnauthorized());
    }

    @Test
    void listsOpenItemsByDefault() throws Exception {
        given(reviews.list(any(), eq(ReviewStatus.OPEN), eq(50))).willReturn(List.of(entry()));

        mvc.perform(get("/api/reviews").with(steward()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("rev_1"))
                .andExpect(jsonPath("$[0].kind").value("DOCUMENT_VERSION"))
                .andExpect(jsonPath("$[0].eligibleRoles[0]").value("STEWARD"))
                .andExpect(jsonPath("$[0].canDecide").value(true));
    }

    @Test
    void acceptsADecisionAndMapsDomainErrors() throws Exception {
        given(reviews.get(any(), eq("rev_1"))).willReturn(entry());

        mvc.perform(post("/api/reviews/rev_1/approve").with(steward()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"ok\",\"classification\":2}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value("rev_1"));
        verify(reviews).decide(any(), eq("rev_1"), eq(true), eq("ok"), eq(2));

        mvc.perform(post("/api/reviews/rev_1/reject").with(steward()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());

        given(reviews.decide(any(), eq("rev_2"), eq(false), eq("no"), eq(null)))
                .willThrow(new ReviewException(ReviewException.Code.CONFLICT, "Review rev_2 is APPROVED"));
        mvc.perform(post("/api/reviews/rev_2/reject").with(steward()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"no\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }
}
