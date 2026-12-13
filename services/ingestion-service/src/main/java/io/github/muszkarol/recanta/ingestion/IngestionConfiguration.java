package io.github.muszkarol.recanta.ingestion;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.ingestion.upload.ContentInspector;
import io.github.muszkarol.recanta.ingestion.upload.UploadService;
import io.github.muszkarol.recanta.ingestion.upload.UploadStore;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class IngestionConfiguration {

    @Bean
    UploadService uploadService(UploadStore uploads, ObjectStorage storage, Relations relations,
            ContentInspector inspector, DomainEventPublisher events, AuditClient audit, IngestionProperties props,
            Clock clock) {
        return new UploadService(uploads, storage, relations, inspector, events, audit, props, clock);
    }
}
