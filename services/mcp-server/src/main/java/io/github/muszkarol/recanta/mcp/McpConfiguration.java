package io.github.muszkarol.recanta.mcp;

import io.github.muszkarol.recanta.commons.security.ResourceMetadataCustomizer;
import io.modelcontextprotocol.server.McpTransportContextExtractor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.function.ServerRequest;

@Configuration(proxyBeanMethods = false)
class McpConfiguration {

    @Bean
    McpTransportContextExtractor<ServerRequest> callerToken() {
        return new CallerToken();
    }

    @Bean
    KnowledgeClient knowledgeClient(RestClient.Builder http, RecantaMcpProperties p) {
        return new KnowledgeClient(http.clone().baseUrl(p.retrievalUrl()).build(),
                http.clone().baseUrl(p.ledgerUrl()).build(), http.clone().baseUrl(p.recallUrl()).build());
    }

    @Bean
    ResourceMetadataCustomizer mcpResourceMetadata(RecantaMcpProperties p) {
        return metadata -> metadata.resource(p.resourceUrl())
                .authorizationServer(p.issuer())
                .scopes(scopes -> scopes.addAll(p.scopes()))
                .resourceName("Recanta knowledge");
    }
}
