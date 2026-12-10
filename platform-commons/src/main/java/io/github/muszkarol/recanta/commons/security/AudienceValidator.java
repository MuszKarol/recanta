package io.github.muszkarol.recanta.commons.security;

import java.util.Collection;
import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/** Rejects tokens whose audience does not include any of the configured audiences. */
public final class AudienceValidator implements OAuth2TokenValidator<Jwt> {

    private final List<String> accepted;

    public AudienceValidator(Collection<String> accepted) {
        this.accepted = List.copyOf(accepted);
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        if (accepted.isEmpty()) {
            return OAuth2TokenValidatorResult.success();
        }
        List<String> audience = token.getAudience();
        if (audience != null && audience.stream().anyMatch(accepted::contains)) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Token audience not accepted", null));
    }
}
