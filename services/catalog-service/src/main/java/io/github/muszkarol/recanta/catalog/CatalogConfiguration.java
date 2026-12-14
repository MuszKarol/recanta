package io.github.muszkarol.recanta.catalog;

import io.github.muszkarol.recanta.catalog.adapter.out.authz.RelationsSpaceAccess;
import io.github.muszkarol.recanta.catalog.application.CatalogReviews;
import io.github.muszkarol.recanta.catalog.application.CatalogService;
import io.github.muszkarol.recanta.catalog.application.CurationPipelineService;
import io.github.muszkarol.recanta.catalog.application.RecallContainmentService;
import io.github.muszkarol.recanta.catalog.application.ReviewService;
import io.github.muszkarol.recanta.catalog.application.port.out.ArtifactRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.DocumentRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.ReviewTaskRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceAccess;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceRepository;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class CatalogConfiguration {

    @Bean
    SpaceAccess spaceAccess(Relations relations) {
        return new RelationsSpaceAccess(relations);
    }

    @Bean
    CatalogService catalogService(SpaceRepository spaces, DocumentRepository documents, SpaceAccess access,
            DomainEventPublisher events, AuditClient audit, Clock clock) {
        return new CatalogService(spaces, documents, access, events, audit, clock);
    }

    @Bean
    CatalogReviews catalogReviews(DomainEventPublisher events, Clock clock) {
        return new CatalogReviews(events, clock);
    }

    @Bean
    CurationPipelineService curationPipelineService(SpaceRepository spaces, DocumentRepository documents,
            ReviewTaskRepository reviews, ArtifactRepository artifacts, DomainEventPublisher events, Clock clock,
            @Value("${recanta.catalog.review-sla:72h}") Duration reviewSla, CatalogReviews reviewQueue,
            @Value("${recanta.catalog.screening:false}") boolean screening,
            @Value("${recanta.catalog.min-quality:50}") int minQuality) {
        return new CurationPipelineService(spaces, documents, reviews, artifacts, events, clock, reviewSla,
                reviewQueue, screening, minQuality);
    }

    @Bean
    ReviewService reviewService(ReviewTaskRepository reviews, DocumentRepository documents,
            ArtifactRepository artifacts, SpaceAccess access, DomainEventPublisher events, AuditClient audit,
            Clock clock, CatalogReviews reviewQueue) {
        return new ReviewService(reviews, documents, artifacts, access, events, audit, clock, reviewQueue);
    }

    @Bean
    RecallContainmentService recallContainmentService(DocumentRepository documents, SpaceRepository spaces,
            DomainEventPublisher events, AuditClient audit, Clock clock) {
        return new RecallContainmentService(documents, spaces, events, audit, clock);
    }
}
