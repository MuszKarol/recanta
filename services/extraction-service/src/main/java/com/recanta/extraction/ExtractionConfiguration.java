package com.recanta.extraction;

import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.commons.storage.ObjectStorage;
import com.recanta.extraction.extract.ExtractionService;
import com.recanta.extraction.extract.ExtractionStore;
import com.recanta.extraction.extract.ReceiptScanner;
import com.recanta.extraction.extract.TextExtractor;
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
