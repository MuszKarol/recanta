package io.github.muszkarol.recanta.access;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param opaUrl   OPA server holding the {@code policy/recanta} bundle
 * @param cacheTtl how long OpenFGA results are reused when no event clears them first
 */
@ConfigurationProperties("recanta.access")
public record AccessProperties(@Nullable String opaUrl, @Nullable Duration cacheTtl, @Nullable Duration opaTimeout) {

    public AccessProperties {
        opaUrl = opaUrl == null ? "http://localhost:8181" : opaUrl;
        cacheTtl = cacheTtl == null ? Duration.ofSeconds(30) : cacheTtl;
        opaTimeout = opaTimeout == null ? Duration.ofMillis(500) : opaTimeout;
    }
}
