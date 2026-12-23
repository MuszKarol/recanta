package com.recanta.recall;

import com.recanta.commons.security.RecantaSecurityAutoConfiguration;
import com.recanta.commons.testing.EndpointSecurityContract;
import com.recanta.recall.application.NotificationReads;
import com.recanta.recall.application.RecallService;
import com.recanta.recall.application.RemediationInputs;
import com.recanta.recall.application.RevocationFeed;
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
