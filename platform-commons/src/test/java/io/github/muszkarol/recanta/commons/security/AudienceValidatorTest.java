package io.github.muszkarol.recanta.commons.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class AudienceValidatorTest {

    private static Jwt withAudience(String aud) {
        return Jwt.withTokenValue("t").header("alg", "none").subject("s").audience(List.of(aud))
                .issuedAt(Instant.EPOCH).expiresAt(Instant.EPOCH.plusSeconds(60)).build();
    }

    @Test
    void acceptsConfiguredAudienceOnly() {
        var validator = new AudienceValidator(List.of("mcp-server", "knowledge-api"));

        assertThat(validator.validate(withAudience("mcp-server")).hasErrors()).isFalse();
        assertThat(validator.validate(withAudience("other")).hasErrors()).isTrue();
    }
}
