package io.github.muszkarol.recanta.commons.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestSizeLimitFilterTest {

    private final RequestSizeLimitFilter filter = new RequestSizeLimitFilter(10);
    private final AtomicReference<HttpServletRequest> passed = new AtomicReference<>();

    private MockHttpServletResponse run(MockHttpServletRequest request) throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> passed.set((HttpServletRequest) req));
        return response;
    }

    @Test
    void refusesADeclaredLengthAboveTheLimitWithoutCallingTheChain() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/x");
        request.setContent(new byte[11]);

        var response = run(request);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("\"code\":\"TOO_LARGE\"");
        assertThat(passed.get()).isNull();
    }

    @Test
    void passesBodiesWithinTheLimit() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/x");
        request.setContent("0123456789".getBytes());

        assertThat(run(request).getStatus()).isEqualTo(200);
        assertThat(passed.get().getInputStream().readAllBytes()).hasSize(10);
    }

    @Test
    void stopsAnUndeclaredBodyOnceItPassesTheLimit() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/x") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContent(new byte[64]);

        run(request);

        assertThatThrownBy(() -> passed.get().getInputStream().readAllBytes())
                .isInstanceOf(RequestSizeLimitFilter.TooLargeException.class);
    }

    @Test
    void refusesANonPositiveLimit() {
        assertThatThrownBy(() -> new RequestSizeLimitFilter(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
