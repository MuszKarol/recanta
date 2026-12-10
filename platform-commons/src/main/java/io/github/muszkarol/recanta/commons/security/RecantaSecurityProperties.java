package io.github.muszkarol.recanta.commons.security;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param publicPaths paths reachable without a token (health probes, metadata documents)
 * @param audiences accepted token audiences; empty disables the audience check
 */
@ConfigurationProperties("recanta.security")
public record RecantaSecurityProperties(@Nullable List<String> publicPaths, @Nullable List<String> audiences) {

    public RecantaSecurityProperties {
        publicPaths = publicPaths == null
                ? List.of("/actuator/health/**", "/actuator/info", "/actuator/prometheus")
                : List.copyOf(publicPaths);
        audiences = audiences == null ? List.of() : List.copyOf(audiences);
    }
}
