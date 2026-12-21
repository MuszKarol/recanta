package io.github.muszkarol.recanta.commons.context;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class CallerContextTest {

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("t")
                .header("alg", "none")
                .issuedAt(Instant.parse("2026-11-23T09:00:00Z"))
                .expiresAt(Instant.parse("2026-11-23T09:05:00Z"));
    }

    @Test
    void readsDelegatedAgentIdentityFromExchangedToken() {
        Jwt jwt = token()
                .subject("user-1")
                .claim("act", Map.of("sub", "support-bot"))
                .claim("azp", "support-bot-client")
                .claim("tenant_id", "acme")
                .claim("purpose", "customer-support")
                .claim("sid", "s-1")
                .claim("scope", "knowledge:search  knowledge:report")
                .jti("jti-1")
                .build();

        CallerContext ctx = CallerContext.from(jwt);

        assertThat(ctx.subjectId()).isEqualTo("user-1");
        assertThat(ctx.actorId()).isEqualTo("support-bot");
        assertThat(ctx.agentId()).isEqualTo("support-bot");
        assertThat(ctx.isDelegated()).isTrue();
        assertThat(ctx.actorType()).isEqualTo("AGENT");
        assertThat(ctx.tokenId()).isEqualTo("jti-1");
        assertThat(ctx.scopes()).containsExactlyInAnyOrder("knowledge:search", "knowledge:report");
    }

    @Test
    void agentActingOnItsOwnUsesClientAsAgentId() {
        Jwt jwt = token().subject("svc-account").claim("azp", "batch-agent").claim("tenant_id", "acme").build();

        CallerContext ctx = CallerContext.from(jwt);

        assertThat(ctx.isDelegated()).isFalse();
        assertThat(ctx.actorType()).isEqualTo("USER");
        assertThat(ctx.agentId()).isEqualTo("batch-agent");
        assertThat(ctx.scopes()).isEmpty();
    }

    @Test
    void rejectsTokenWithoutTenant() {
        Jwt jwt = token().subject("user-1").build();

        assertThatThrownBy(() -> CallerContext.from(jwt))
                .isInstanceOf(MissingClaimException.class)
                .hasMessageContaining("tenant_id");
    }
}
