package io.github.muszkarol.recanta.reviews.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.events.ReviewRequested;
import io.github.muszkarol.recanta.contracts.events.ReviewStateChanged;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.contracts.model.ReviewStatus;
import io.github.muszkarol.recanta.contracts.model.ReviewerRole;
import io.github.muszkarol.recanta.reviews.domain.DecisionState;
import io.github.muszkarol.recanta.reviews.domain.ReviewException.Code;
import io.github.muszkarol.recanta.reviews.domain.ReviewException;
import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ReviewsTest {

    static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    final MutableClock clock = new MutableClock(NOW);
    final InMemoryReviewStore store = new InMemoryReviewStore();
    final InMemoryRelations relations = new InMemoryRelations(clock);
    final List<EventEnvelope<?>> events = new ArrayList<>();
    final List<AuditEvent> audit = new ArrayList<>();
    final Reviews reviews = new Reviews(store, (user, relation) -> relations.listObjects(RelationTuple.user(user),
            relation, "space"), (topic, e) -> events.add(e), audit::add, clock, 100);
    final ReviewProjection projection = new ReviewProjection(store, audit::add, clock);

    ReviewsTest() {
        relations.write(List.of(
                RelationTuple.of(RelationTuple.user("steward-1"), "steward", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("steward-2"), "steward", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("steward-2"), "steward", RelationTuple.space("spc_hr")),
                RelationTuple.of(RelationTuple.user("owner-1"), "owner", RelationTuple.space("spc_docs"))));
    }

    static CallerContext caller(String subject, String... scopes) {
        return new CallerContext("acme", subject, null, "console", null, "sid", "jti", Set.of(scopes));
    }

    static ReviewRequested recall(List<String> spaces, @Nullable Instant dueAt) {
        return new ReviewRequested("acme", ReviewKind.RECALL, "rcl_1", "Wrong refund policy", spaces, "steward-1", 2,
                List.of(new ReviewerRole("STEWARD", "steward", "recall:approve"),
                        new ReviewerRole("DPO", null, "recall:dpo")),
                Map.of("severity", "CRITICAL"), NOW, dueAt);
    }

    ReviewItem requested(List<String> spaces) {
        projection.onRequested(recall(spaces, NOW.plus(Duration.ofHours(4))));
        return store.items.values().iterator().next();
    }

    @Test
    void listsOnlyWhatTheCallerQualifiesForSubmittedOrDecided() {
        ReviewItem item = requested(List.of("spc_docs", "spc_hr"));

        assertThat(reviews.list(caller("steward-2", "recall:approve"), null, 50)).singleElement().satisfies(e -> {
            assertThat(e.roles()).containsExactly("STEWARD");
            assertThat(e.canDecide()).isTrue();
        });
        // steward on one of the two spaces only, and without the scope the role names
        assertThat(reviews.list(caller("steward-1", "recall:approve"), null, 50)).singleElement()
                .satisfies(e -> assertThat(e.canDecide()).isFalse());
        assertThat(reviews.list(caller("steward-2"), null, 50)).isEmpty();
        assertThat(reviews.list(caller("dana", "recall:dpo"), null, 50)).singleElement()
                .satisfies(e -> assertThat(e.roles()).containsExactly("DPO"));
        assertThat(reviews.list(caller("owner-1", "recall:approve"), null, 50)).isEmpty();
        assertThatThrownBy(() -> reviews.get(caller("owner-1"), item.id()))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.NOT_FOUND));
    }

    @Test
    void publishesADecisionWithTheScopesTheRolesName() {
        ReviewItem item = requested(List.of("spc_docs"));

        reviews.decide(caller("steward-2", "recall:approve", "audit:read"), item.id(), true, "Confirmed", null);

        ReviewDecisionMade decision = (ReviewDecisionMade) events.getFirst().payload();
        assertThat(decision.reviewId()).isEqualTo(item.id());
        assertThat(decision.subjectId()).isEqualTo("rcl_1");
        assertThat(decision.kind()).isEqualTo(ReviewKind.RECALL);
        assertThat(decision.reviewerScopes()).containsExactly("recall:approve");
        assertThat(audit).extracting(AuditEvent::action).containsExactly("review.approved");
        assertThat(store.items.get(item.id()).decisions()).singleElement()
                .satisfies(d -> assertThat(d.state()).isEqualTo(DecisionState.PENDING));
    }

    @Test
    void refusesAgentsAndReviewersWithoutARole() {
        ReviewItem item = requested(List.of("spc_docs"));
        CallerContext agent = new CallerContext("acme", "steward-2", "support-bot", "support-bot", "support", null,
                "jti", Set.of("recall:approve"));

        assertThatThrownBy(() -> reviews.decide(agent, item.id(), true, null, null))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.FORBIDDEN));
        assertThatThrownBy(() -> reviews.decide(caller("viewer-1", "recall:approve"), item.id(), true, null, null))
                .isInstanceOfSatisfying(ReviewException.class, e -> assertThat(e.code()).isEqualTo(Code.FORBIDDEN));
        assertThat(events).isEmpty();
    }

    @Test
    void followsTheOwnersStateAndRefusals() {
        ReviewItem item = requested(List.of("spc_docs"));
        reviews.decide(caller("steward-2", "recall:approve"), item.id(), true, null, null);
        reviews.decide(caller("dana", "recall:dpo"), item.id(), true, null, null);

        projection.onStateChanged(new ReviewStateChanged("acme", ReviewKind.RECALL, "rcl_1", ReviewStatus.OPEN,
                List.of("steward-2"), null, "dana", "DPO approvals need an assessed recall", NOW));

        ReviewItem after = store.items.get(item.id());
        assertThat(after.approvedBy()).containsExactly("steward-2");
        assertThat(after.decisions()).extracting(d -> d.state())
                .containsExactly(DecisionState.ACCEPTED, DecisionState.REFUSED);
        assertThat(reviews.get(caller("dana", "recall:dpo"), item.id()).canDecide()).isTrue();

        projection.onStateChanged(new ReviewStateChanged("acme", ReviewKind.RECALL, "rcl_1", ReviewStatus.APPROVED,
                List.of("steward-2", "dpo-2"), null, null, null, NOW));
        assertThat(store.items.get(item.id()).status())
                .isEqualTo(io.github.muszkarol.recanta.reviews.domain.ReviewStatus.APPROVED);
        assertThat(reviews.list(caller("steward-2", "recall:approve"), null, 50)).singleElement()
                .satisfies(e -> assertThat(e.canDecide()).isFalse());
    }

    @Test
    void ignoresTheStateOfAnUnknownReview() {
        projection.onStateChanged(new ReviewStateChanged("acme", ReviewKind.GRANT, "grt_x", ReviewStatus.APPROVED,
                List.of("steward-2"), null, null, null, NOW));

        assertThat(store.items).isEmpty();
    }

    @Test
    void marksOverdueItemsOnce() {
        ReviewItem item = requested(List.of("spc_docs"));
        clock.advance(Duration.ofHours(5));

        assertThat(projection.markOverdue(10)).isEqualTo(1);
        assertThat(projection.markOverdue(10)).isZero();
        assertThat(store.items.get(item.id()).overdueAt()).isEqualTo(NOW.plus(Duration.ofHours(5)));
        assertThat(audit).extracting(AuditEvent::action).containsExactly("review.overdue");
        assertThat(reviews.get(caller("steward-2", "recall:approve"), item.id()).overdue()).isTrue();
    }

    static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
