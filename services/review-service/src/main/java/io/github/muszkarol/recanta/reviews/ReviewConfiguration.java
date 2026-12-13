package io.github.muszkarol.recanta.reviews;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.reviews.application.ReviewProjection;
import io.github.muszkarol.recanta.reviews.application.Reviews;
import io.github.muszkarol.recanta.reviews.application.port.out.ReviewRepository;
import io.github.muszkarol.recanta.reviews.application.port.out.ReviewerDirectory;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ReviewConfiguration {

    @Bean
    Reviews reviews(ReviewRepository reviews, ReviewerDirectory directory, DomainEventPublisher events,
            AuditClient audit, Clock clock, ReviewProperties properties) {
        return new Reviews(reviews, directory, events, audit, clock, properties.maxPage());
    }

    @Bean
    ReviewProjection reviewProjection(ReviewRepository reviews, AuditClient audit, Clock clock) {
        return new ReviewProjection(reviews, audit, clock);
    }
}
