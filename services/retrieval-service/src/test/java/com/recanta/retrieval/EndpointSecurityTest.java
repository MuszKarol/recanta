package com.recanta.retrieval;

import com.recanta.commons.security.RecantaSecurityAutoConfiguration;
import com.recanta.commons.testing.EndpointSecurityContract;
import com.recanta.retrieval.application.GrantService;
import com.recanta.retrieval.application.RetrievalService;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    GrantService grantService;

    @MockitoBean
    RetrievalService retrievalService;

    @MockitoBean
    JwtDecoder decoder;

    @Override
    protected JwtDecoder decoder() {
        return decoder;
    }

    @Override
    protected int expectedEndpoints() {
        return 11;
    }
}
