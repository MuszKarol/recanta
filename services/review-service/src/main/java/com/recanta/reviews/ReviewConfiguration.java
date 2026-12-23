package com.recanta.reviews;

import com.recanta.commons.audit.AuditClient;
import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.reviews.application.ReviewProjection;
import com.recanta.reviews.application.Reviews;
import com.recanta.reviews.application.port.out.ReviewRepository;
import com.recanta.reviews.application.port.out.ReviewerDirectory;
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
