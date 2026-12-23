package com.recanta.reviews.adapter.schedule;

import com.recanta.reviews.ReviewProperties;
import com.recanta.reviews.application.ReviewProjection;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class OverdueSchedule {

    private final ReviewProjection projection;
    private final ReviewProperties properties;

    OverdueSchedule(ReviewProjection projection, ReviewProperties properties) {
        this.projection = projection;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${recanta.reviews.overdue-interval:5m}", initialDelayString = "30s")
    void markOverdue() {
        while (projection.markOverdue(properties.overdueBatch()) == properties.overdueBatch()) {
            // a full batch may leave more behind
        }
    }
}
