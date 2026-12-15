package io.github.muszkarol.recanta.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ConnectException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.client.ResourceAccessException;

class UpstreamUnavailableResolverTest {

    private final UpstreamUnavailableResolver resolver = new UpstreamUnavailableResolver();

    @Test
    void answersUnreachableUpstreamWithRetryableProblem() throws Exception {
        var response = new MockHttpServletResponse();

        var result = resolver.resolveException(new MockHttpServletRequest("GET", "/api/trace/stats"), response, null,
                new ResourceAccessException("I/O error", new ConnectException("Connection refused")));

        assertThat(result).isNotNull();
        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Retry-After")).isEqualTo("5");
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getContentAsString()).contains("\"status\":503", "not reachable");
    }

    @Test
    void leavesOtherExceptionsToSpring() {
        var response = new MockHttpServletResponse();

        var result = resolver.resolveException(new MockHttpServletRequest(), response, null,
                new IllegalStateException("bug"));

        assertThat(result).isNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void leavesCommittedResponsesAlone() throws Exception {
        var response = new MockHttpServletResponse();
        response.setCommitted(true);

        var result = resolver.resolveException(new MockHttpServletRequest(), response, null,
                new ResourceAccessException("I/O error"));

        assertThat(result).isNull();
    }
}
