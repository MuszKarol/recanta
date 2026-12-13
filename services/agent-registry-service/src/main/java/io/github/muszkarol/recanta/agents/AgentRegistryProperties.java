package io.github.muszkarol.recanta.agents;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param webhookHosts  hosts agent webhooks may point to; a leading dot allows subdomains
 * @param insecureHosts hosts allowed over plain HTTP, for local development only
 */
@ConfigurationProperties("recanta.agents")
public record AgentRegistryProperties(@Nullable List<String> webhookHosts, @Nullable List<String> insecureHosts) {

    public AgentRegistryProperties {
        webhookHosts = webhookHosts == null ? List.of() : List.copyOf(webhookHosts);
        insecureHosts = insecureHosts == null ? List.of() : List.copyOf(insecureHosts);
    }
}
