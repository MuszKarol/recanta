package io.github.muszkarol.recanta.cleaning;

import io.github.muszkarol.recanta.cleaning.clean.CleaningService;
import io.github.muszkarol.recanta.cleaning.clean.CleaningStore;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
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
