package com.recanta.notifications;

import com.recanta.commons.security.RecantaSecurityAutoConfiguration;
import com.recanta.commons.testing.EndpointSecurityContract;
import com.recanta.notifications.application.DispatchQueries;
import com.recanta.notifications.application.ReadReceipts;
import com.recanta.notifications.application.TemplateService;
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
