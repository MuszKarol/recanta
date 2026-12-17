package io.github.muszkarol.recanta.recall;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.commons.testing.EndpointSecurityContract;
import io.github.muszkarol.recanta.recall.application.NotificationReads;
import io.github.muszkarol.recanta.recall.application.RecallService;
import io.github.muszkarol.recanta.recall.application.RemediationInputs;
import io.github.muszkarol.recanta.recall.application.RevocationFeed;
import java.util.Set;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    NotificationReads notificationReads;

    @MockitoBean
    RecallService recallService;

    @MockitoBean
    RemediationInputs remediationInputs;

    @MockitoBean
    RevocationFeed revocationFeed;

    @MockitoBean
    JwtDecoder decoder;

    @Override
    protected JwtDecoder decoder() {
        return decoder;
    }

    @Override
    protected int expectedEndpoints() {
        return 16;
    }

    @Override
    protected Set<String> publicPatterns() {
        return Set.of("/api/notifications/{notificationId}/read");
    }
}
