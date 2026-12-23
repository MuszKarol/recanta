package io.github.muszkarol.recanta.knowledge;

import java.util.EnumMap;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class KnowledgeApiConfiguration {

    @Bean
    Relay relay(RestClient.Builder http, KnowledgeApiProperties p) {
        Map<Backend, RestClient> clients = new EnumMap<>(Backend.class);
        clients.put(Backend.RETRIEVAL, http.clone().baseUrl(p.retrievalUrl()).build());
        clients.put(Backend.LEDGER, http.clone().baseUrl(p.ledgerUrl()).build());
        clients.put(Backend.RECALL, http.clone().baseUrl(p.recallUrl()).build());
        return new Relay(clients);
    }
}
