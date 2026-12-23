package com.recanta.steward;

import com.recanta.commons.security.RecantaSecurityAutoConfiguration;
import com.recanta.commons.testing.EndpointSecurityContract;
import com.recanta.steward.proposal.ChangeReviews;
import com.recanta.steward.remediation.Remediations;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(properties = "recanta.steward.remediation.enabled=true")
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    ChangeReviews changeReviews;

    @MockitoBean
    Remediations remediations;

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
}
