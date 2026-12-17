package io.github.muszkarol.recanta.notifications;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.commons.testing.EndpointSecurityContract;
import io.github.muszkarol.recanta.notifications.application.DispatchQueries;
import io.github.muszkarol.recanta.notifications.application.ReadReceipts;
import io.github.muszkarol.recanta.notifications.application.TemplateService;
import java.util.Set;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    DispatchQueries dispatchQueries;

    @MockitoBean
    ReadReceipts readReceipts;

    @MockitoBean
    TemplateService templateService;

    @MockitoBean
    JwtDecoder decoder;

    @Override
    protected JwtDecoder decoder() {
        return decoder;
    }

    @Override
    protected int expectedEndpoints() {
        return 6;
    }

    @Override
    protected Set<String> publicPatterns() {
        return Set.of("/api/notifications/{notificationId}/read");
    }
}
