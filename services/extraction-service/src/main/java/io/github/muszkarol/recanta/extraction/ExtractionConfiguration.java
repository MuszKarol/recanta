package io.github.muszkarol.recanta.extraction;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.extraction.extract.ExtractionService;
import io.github.muszkarol.recanta.extraction.extract.ExtractionStore;
import io.github.muszkarol.recanta.extraction.extract.ReceiptScanner;
import io.github.muszkarol.recanta.extraction.extract.TextExtractor;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class ExtractionConfiguration {

    @Bean
    TextExtractor textExtractor(ExtractionProperties props) {
        return new TextExtractor(props.maxTextCharacters(), props.ocr());
    }

    @Bean
    ExtractionService extractionService(ExtractionStore extractions, ObjectStorage storage, TextExtractor extractor,
            JsonMapper json, DomainEventPublisher events, ExtractionProperties props, Clock clock) {
        return new ExtractionService(extractions, storage, extractor, new ReceiptScanner(json), events,
                props.textBucket(), clock);
    }
}
