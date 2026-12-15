package io.github.muszkarol.recanta.agents.domain;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Agent webhook endpoints must be HTTPS on an allow-listed host, so revocations cannot be sent to arbitrary
 * addresses. Plain HTTP is accepted only for hosts listed for local development.
 *
 * @param allowedHosts exact hosts, or suffixes starting with a dot such as {@code .agents.example.com}
 */
public record WebhookPolicy(List<String> allowedHosts, List<String> insecureHosts) {

    public WebhookPolicy {
        allowedHosts = allowedHosts.stream().map(h -> h.toLowerCase(Locale.ROOT)).toList();
        insecureHosts = insecureHosts.stream().map(h -> h.toLowerCase(Locale.ROOT)).toList();
    }

    public @Nullable URI check(@Nullable String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException e) {
            throw new AgentException(AgentException.Code.INVALID, "Webhook URL is not a valid URI", e);
        }
        String host = uri.getHost() == null ? null : uri.getHost().toLowerCase(Locale.ROOT);
        if (host == null || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw invalid("Webhook URL needs a host and no user info or fragment");
        }
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        boolean devHttp = "http".equalsIgnoreCase(uri.getScheme()) && insecureHosts.contains(host);
        if (!https && !devHttp) {
            throw invalid("Webhook URL must use HTTPS");
        }
        if (!devHttp && !allowed(host)) {
            throw invalid("Webhook host " + host + " is not on the allow list");
        }
        return uri;
    }

    private boolean allowed(String host) {
        return allowedHosts.stream().anyMatch(a -> a.startsWith(".") ? host.endsWith(a) : host.equals(a));
    }

    private static AgentException invalid(String message) {
        return new AgentException(AgentException.Code.INVALID, message);
    }
}
