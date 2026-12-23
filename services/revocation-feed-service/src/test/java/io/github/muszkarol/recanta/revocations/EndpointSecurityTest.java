package io.github.muszkarol.recanta.revocations;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.commons.testing.EndpointSecurityContract;
import io.github.muszkarol.recanta.revocations.application.DeliveryQueries;
import io.github.muszkarol.recanta.revocations.application.WebhookSecrets;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    DeliveryQueries deliveryQueries;

    @MockitoBean
    WebhookSecrets webhookSecrets;

    @MockitoBean
    JwtDecoder decoder;

    @Override
    protected JwtDecoder decoder() {
        return decoder;
    }

    @Override
    protected int expectedEndpoints() {
        return 2;
    }
}
