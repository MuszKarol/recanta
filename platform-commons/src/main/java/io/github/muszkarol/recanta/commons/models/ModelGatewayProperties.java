package io.github.muszkarol.recanta.commons.models;

import java.net.URI;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param url                base URL of model-gateway
 * @param clientRegistration the OAuth2 client-credentials registration used for its tokens
 */
@ConfigurationProperties("recanta.model-gateway")
public record ModelGatewayProperties(URI url, @Nullable String clientRegistration) {

    public ModelGatewayProperties {
        clientRegistration = clientRegistration == null ? "model-gateway" : clientRegistration;
    }
}
