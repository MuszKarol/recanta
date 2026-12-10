package io.github.muszkarol.recanta.notifications.adapter.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.notifications.application.DispatchQueries;
import io.github.muszkarol.recanta.notifications.application.ReadReceipts;
import io.github.muszkarol.recanta.notifications.application.TemplateService;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import io.github.muszkarol.recanta.notifications.domain.NotificationException;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateText;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(controllers = {TemplateController.class, NotificationController.class})
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
@TestPropertySource(properties = "recanta.security.public-paths=/api/notifications/*/read")
class NotificationWebTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    TemplateService templates;

    @MockitoBean
    DispatchQueries dispatches;

    @MockitoBean
    ReadReceipts reads;

    static RequestPostProcessor stefan() {
        return jwt().jwt(j -> j.subject("stefan").claim("tenant_id", "acme").claim("scope", "recall:write"));
    }

    @Test
    void draftsATemplate() throws Exception {
        given(templates.draft(any(), eq(RecallType.ERROR), eq("Recall {{recallId}}"), eq("{{readLink}}")))
                .willReturn(Template.draft("tpl_1", "acme", RecallType.ERROR, 1,
                        new TemplateText("Recall {{recallId}}", "{{readLink}}"), "stefan", T0));

        mvc.perform(post("/api/notification-templates").with(stefan()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"recallType":"ERROR","subject":"Recall {{recallId}}","body":"{{readLink}}"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void validationErrorsBecomeProblems() throws Exception {
        given(templates.approve(any(), eq("tpl_1")))
                .willThrow(new NotificationException(NotificationException.Code.FORBIDDEN, "Own template"));

        mvc.perform(post("/api/notification-templates/tpl_1/approve").with(stefan()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void listsDispatchesWithoutTemplateValues() throws Exception {
        given(dispatches.forRecall(any(), eq("rcl_1"))).willReturn(List.of(new Dispatch("ndp_1", "acme", "ntf_1",
                "rcl_1", "anna", NotificationKind.INITIAL, RecallType.ERROR, Severity.LOW,
                Map.of("reason", "secret"), DispatchStatus.SENT, NotificationChannel.SLACK, 1, T0, null, T0, T0)));

        mvc.perform(get("/api/notifications").param("recallId", "rcl_1").with(stefan()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].channel").value("SLACK"))
                .andExpect(jsonPath("$[0].values").doesNotExist());
    }

    @Test
    void theReadLinkNeedsNoLogin() throws Exception {
        given(reads.confirm("ntf_1", "good")).willReturn(true);

        mvc.perform(get("/api/notifications/ntf_1/read").param("token", "good"))
                .andExpect(status().isOk())
                .andExpect(content().string("Thank you. Your confirmation has been recorded."));
        mvc.perform(get("/api/notifications/ntf_1/read").param("token", "bad")).andExpect(status().isNotFound());
    }

    @Test
    void everythingElseNeedsAToken() throws Exception {
        mvc.perform(get("/api/notifications").param("recallId", "rcl_1")).andExpect(status().isUnauthorized());
    }
}
