package com.recanta.cleaning;

import com.recanta.cleaning.clean.CleaningService;
import com.recanta.cleaning.clean.CleaningStore;
import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.commons.storage.ObjectStorage;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class CleaningConfiguration {

    @Bean
    CleaningService cleaningService(CleaningStore store, ObjectStorage storage, DomainEventPublisher events,
            CleaningProperties props, Clock clock) {
        return new CleaningService(store, storage, events, props.cleanBucket(), props.nearDuplicateDistance(), clock);
    }
}
