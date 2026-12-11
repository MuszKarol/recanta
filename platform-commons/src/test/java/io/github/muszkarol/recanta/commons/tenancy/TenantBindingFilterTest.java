package io.github.muszkarol.recanta.commons.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class TenantBindingFilterTest {

    private final AtomicReference<@Nullable String> seen = new AtomicReference<>();
    private final MockFilterChain chain = new MockFilterChain(new jakarta.servlet.http.HttpServlet() {
        @Override
        protected void service(jakarta.servlet.http.HttpServletRequest req,
                jakarta.servlet.http.HttpServletResponse res) {
            seen.set(TenantScope.current());
        }
    });

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bindsTheTenantOfTheTokenForTheRequest() throws Exception {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("anna").claim("tenant_id", "acme")
                .issuedAt(Instant.EPOCH).expiresAt(Instant.EPOCH.plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        new TenantBindingFilter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(seen.get()).isEqualTo("acme");
        assertThat(TenantScope.current()).isNull();
    }

    @Test
    void anonymousRequestsBindNoTenant() throws Exception {
        new TenantBindingFilter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(seen.get()).isNull();
    }
}
