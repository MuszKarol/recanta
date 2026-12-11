package io.github.muszkarol.recanta.reviews.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import io.github.muszkarol.recanta.reviews.domain.ReviewKind;
import io.github.muszkarol.recanta.reviews.domain.ReviewRequest;
import io.github.muszkarol.recanta.reviews.domain.ReviewStatus;
import io.github.muszkarol.recanta.reviews.domain.ReviewerRole;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class ReviewPersistenceIT {

    static final Instant T0 = Instant.parse("2026-12-11T09:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcReviewStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        store = new JdbcReviewStore(JdbcClient.create(ds), JsonMapper.builder().build());
    }

    static ReviewItem open(String id, String subject, Instant dueAt) {
        return ReviewItem.open(id, new ReviewRequest("acme", ReviewKind.RECALL, subject, "Wrong refund policy",
                List.of("spc_docs"), "steward-1", 2, List.of(new ReviewerRole("STEWARD", "steward", "recall:approve"),
                        new ReviewerRole("DPO", null, "recall:dpo")),
                Map.of("severity", "CRITICAL"), T0, dueAt), T0);
    }

    @Test
    void storesAnItemWithItsDecisionsAndState() {
        ReviewItem item = open("rev_p1", "rcl_1", T0.plus(Duration.ofHours(4)));
        store.save(item);
        ReviewItem decided = item.decide("steward-2", true, "ok", null, T0).decide("dana", false, "no basis", null,
                T0);
        store.save(decided);
        ReviewItem settled = decided.stateChanged(ReviewStatus.REJECTED, List.of("steward-2"), "dana", null, null,
                T0.plusSeconds(5));
        store.save(settled);

        assertThat(store.find("acme", "rev_p1")).contains(settled);
        assertThat(store.lockBySubject("acme", ReviewKind.RECALL, "rcl_1")).contains(settled);
        assertThat(store.find("other", "rev_p1")).isEmpty();
        assertThat(store.list("acme", ReviewStatus.REJECTED, 10)).extracting(ReviewItem::id).contains("rev_p1");
    }

    @Test
    void findsEachOverdueItemOnce() {
        ReviewItem due = open("rev_p2", "rcl_2", T0.plus(Duration.ofMinutes(1)));
        store.save(due);
        store.save(open("rev_p3", "rcl_3", T0.plus(Duration.ofDays(2))));
        Instant late = T0.plus(Duration.ofHours(1));

        assertThat(store.newlyOverdue(late, 10)).extracting(ReviewItem::id).containsExactly("rev_p2");
        store.save(due.markedOverdue(late));
        assertThat(store.newlyOverdue(late, 10)).isEmpty();
    }
}
