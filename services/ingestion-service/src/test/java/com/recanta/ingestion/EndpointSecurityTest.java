package com.recanta.ingestion;

import com.recanta.commons.security.RecantaSecurityAutoConfiguration;
import com.recanta.commons.testing.EndpointSecurityContract;
import com.recanta.ingestion.connector.ConnectorService;
import com.recanta.ingestion.pipeline.PipelineStore;
import com.recanta.ingestion.upload.UploadService;
import com.recanta.ingestion.upload.UploadStore;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    ConnectorService connectorService;

    @MockitoBean
    PipelineStore pipelineStore;

    @MockitoBean
    UploadService uploadService;

    @MockitoBean
    UploadStore uploadStore;

    @MockitoBean
    JwtDecoder decoder;

    @Override
    protected JwtDecoder decoder() {
        return decoder;
    }

    @Override
    protected int expectedEndpoints() {
        return 12;
    }
}
