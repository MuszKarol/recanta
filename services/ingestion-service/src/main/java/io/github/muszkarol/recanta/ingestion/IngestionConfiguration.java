package io.github.muszkarol.recanta.ingestion;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.ingestion.extraction.ExtractionService;
import io.github.muszkarol.recanta.ingestion.extraction.ReceiptScanner;
import io.github.muszkarol.recanta.ingestion.extraction.TextExtractor;
import io.github.muszkarol.recanta.ingestion.upload.ContentInspector;
import io.github.muszkarol.recanta.ingestion.upload.UploadService;
import io.github.muszkarol.recanta.ingestion.upload.UploadStore;
import java.time.Clock;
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

    @Bean
    TextExtractor textExtractor(IngestionProperties props) {
        return new TextExtractor(props.maxTextCharacters());
    }

    @Bean
    ExtractionService extractionService(UploadStore uploads, ObjectStorage storage, TextExtractor extractor,
            JsonMapper json, DomainEventPublisher events, IngestionProperties props, Clock clock) {
        return new ExtractionService(uploads, storage, extractor, new ReceiptScanner(json), events, props, clock);
    }
}
