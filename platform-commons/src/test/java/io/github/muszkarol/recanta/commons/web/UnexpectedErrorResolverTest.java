package io.github.muszkarol.recanta.commons.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

class UnexpectedErrorResolverTest {

    private final UnexpectedErrorResolver resolver = new UnexpectedErrorResolver();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void answersAProblemWithoutInternals() throws Exception {
        MDC.put("traceId", "abc123");
        var response = new MockHttpServletResponse();

        var result = resolver.resolveException(new MockHttpServletRequest("GET", "/api/recalls/\"x\""), response, null,
                new NullPointerException("secret.internal.field was null"));

        assertThat(result).isNotNull();
        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getContentAsString())
                .contains("\"code\":\"INTERNAL\"", "\"traceId\":\"abc123\"", "/api/recalls/\\\"x\\\"")
                .doesNotContain("secret");
    }

    @Test
    void leavesSecurityExceptionsToSpringSecurity() {
        var result = resolver.resolveException(new MockHttpServletRequest(), new MockHttpServletResponse(), null,
                new AccessDeniedException("denied"));

        assertThat(result).isNull();
    }

    @Test
    void leavesCommittedResponsesAlone() {
        var response = new MockHttpServletResponse();
        response.setCommitted(true);

        assertThat(resolver.resolveException(new MockHttpServletRequest(), response, null, new IllegalStateException()))
                .isNull();
    }
}
