package com.recanta.models;

import com.recanta.commons.security.RecantaSecurityAutoConfiguration;
import com.recanta.commons.testing.EndpointSecurityContract;
import com.recanta.models.application.ModelService;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    ModelService modelService;

    @MockitoBean
    JwtDecoder decoder;

    @Override
    protected JwtDecoder decoder() {
        return decoder;
    }

    @Override
    protected int expectedEndpoints() {
        return 4;
    }
}
