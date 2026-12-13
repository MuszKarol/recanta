package io.github.muszkarol.recanta.commons.context;

import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public final class CallerContexts {

    private CallerContexts() {}

    public static Optional<CallerContext> current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return Optional.of(CallerContext.from(jwtAuth.getToken()));
        }
        return Optional.empty();
    }

    public static CallerContext require() {
        return current().orElseThrow(() -> new IllegalStateException("No authenticated caller"));
    }
}
