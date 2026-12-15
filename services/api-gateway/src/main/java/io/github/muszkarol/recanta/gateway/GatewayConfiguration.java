package io.github.muszkarol.recanta.gateway;

import io.github.muszkarol.recanta.commons.security.ResourceMetadataCustomizer;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
class GatewayConfiguration {

    /** Before Spring Security, so no later filter or route sees the blocked headers. */
    @Bean
    FilterRegistrationBean<InternalHeadersFilter> internalHeadersFilter() {
        var registration = new FilterRegistrationBean<>(
                new InternalHeadersFilter(List.of("Recanta-Channel", "Recanta-Tool")));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }

    @Bean
    @ConditionalOnMissingBean
    RateLimiter rateLimiter(StringRedisTemplate redis, MeterRegistry meters) {
        return new RedisRateLimiter(redis, meters);
    }

    /** After the security filter chain (order -100), which puts the validated token in the context. */
    @Bean
    FilterRegistrationBean<ClientRateLimitFilter> clientRateLimitFilter(RateLimiter limiter,
            RateLimitProperties properties) {
        var registration = new FilterRegistrationBean<>(new ClientRateLimitFilter(limiter, properties));
        registration.setOrder(0);
        return registration;
    }

    @Bean
    UpstreamUnavailableResolver upstreamUnavailableResolver() {
        return new UpstreamUnavailableResolver();
    }

    /** MCP clients discover the authorization server here when the gateway answers 401. */
    @Bean
    ResourceMetadataCustomizer edgeResourceMetadata(EdgeProperties edge) {
        return metadata -> metadata.resource(edge.resourceUrl())
                .authorizationServer(edge.issuer())
                .scopes(scopes -> scopes.addAll(edge.scopes()))
                .resourceName("Recanta knowledge");
    }

    /** Picked up by the shared security chain; preflight requests are answered before authentication. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(EdgeProperties edge) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(edge.allowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "traceparent", "tracestate"));
        cors.setExposedHeaders(List.of("Location", "Retry-After", ClientRateLimitFilter.REMAINING_HEADER));
        cors.setMaxAge(Duration.ofHours(1));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
