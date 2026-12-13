package io.github.muszkarol.recanta.ingestion;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.ingestion.connector.ConfluenceConnector;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorSync;
import io.github.muszkarol.recanta.ingestion.connector.S3Connector;
import io.github.muszkarol.recanta.ingestion.connector.SourceConnector;
import io.github.muszkarol.recanta.ingestion.connector.SourceStore;
import io.github.muszkarol.recanta.ingestion.upload.ContentInspector;
import io.github.muszkarol.recanta.ingestion.upload.UploadService;
import io.github.muszkarol.recanta.ingestion.upload.UploadStore;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class IngestionConfiguration {

    @Bean
    UploadService uploadService(UploadStore uploads, ObjectStorage storage, Relations relations,
            ContentInspector inspector, DomainEventPublisher events, AuditClient audit, IngestionProperties props,
            Clock clock) {
        return new UploadService(uploads, storage, relations, inspector, events, audit, props, clock);
    }

    @Bean(destroyMethod = "close")
    S3Connector s3Connector() {
        return new S3Connector();
    }

    @Bean
    ConfluenceConnector confluenceConnector(JsonMapper json) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        return new ConfluenceConnector(http, json, Duration.ofSeconds(30));
    }

    @Bean
    ConnectorService connectorService(SourceStore store, List<SourceConnector> connectors, Relations relations,
            AuditClient audit, ConnectorProperties props, Clock clock) {
        return new ConnectorService(store, connectors, relations, audit, props, clock);
    }

    @Bean
    ConnectorSync connectorSync(SourceStore store, List<SourceConnector> connectors, UploadService uploads,
            AuditClient audit, ConnectorProperties props, Clock clock) {
        return new ConnectorSync(store, connectors, uploads, audit, props, clock);
    }
}
