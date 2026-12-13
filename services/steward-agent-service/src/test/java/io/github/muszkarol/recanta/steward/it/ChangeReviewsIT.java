package io.github.muszkarol.recanta.steward.it;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.steward.classify.Reason;
import io.github.muszkarol.recanta.steward.proposal.ChangeReview;
import io.github.muszkarol.recanta.steward.proposal.ChangeReviews;
import io.github.muszkarol.recanta.steward.proposal.Outcome;
import io.github.muszkarol.recanta.steward.text.VersionTexts;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.time.Instant;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class ChangeReviewsIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    static ChangeReviews reviews;
    static VersionTexts texts;

    @BeforeAll
    static void migrate() throws ReflectiveOperationException {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        JdbcClient jdbc = JdbcClient.create(ds);
        reviews = (ChangeReviews) create("io.github.muszkarol.recanta.steward.proposal.JdbcChangeReviews", jdbc);
        texts = (VersionTexts) create("io.github.muszkarol.recanta.steward.text.JdbcVersionTexts", jdbc);
    }

    private static Object create(String type, JdbcClient jdbc) throws ReflectiveOperationException {
        Constructor<?> ctor = Class.forName(type).getDeclaredConstructor(JdbcClient.class);
        ctor.setAccessible(true);
        return ctor.newInstance(jdbc);
    }

    private static ChangeReview review(String tenant, String version, Outcome outcome, @Nullable String recallId) {
        return new ChangeReview(tenant, version, "prev_" + version, "doc_1", 2, Set.of(Reason.NUMBERS, Reason.DATES),
                "Changed numbers", outcome, recallId, "imp_1", T0, null);
    }

    @Test
    void tracksProposalsUntilReviewersDecide() {
        reviews.save(review("acme", "ver_a", Outcome.PROPOSED, "rcl_a"));
        reviews.save(review("acme", "ver_b", Outcome.PROPOSED, "rcl_b"));
        reviews.save(review("acme", "ver_c", Outcome.COSMETIC, null));
        reviews.save(review("acme", "ver_a", Outcome.COSMETIC, null));

        assertThat(reviews.decide("acme", "rcl_a", Outcome.ACCEPTED, T0.plusSeconds(60))).isTrue();
        assertThat(reviews.decide("acme", "rcl_a", Outcome.REJECTED, T0.plusSeconds(90))).isFalse();
        assertThat(reviews.decide("acme", "rcl_b", Outcome.REJECTED, T0.plusSeconds(90))).isTrue();
        assertThat(reviews.decide("acme", "rcl_unknown", Outcome.ACCEPTED, T0)).isFalse();

        ChangeReview a = reviews.find("acme", "ver_a").orElseThrow();
        assertThat(a.outcome()).isEqualTo(Outcome.ACCEPTED);
        assertThat(a.decidedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(a.reasons()).containsExactlyInAnyOrder(Reason.NUMBERS, Reason.DATES);
        assertThat(reviews.countByOutcome("acme")).containsEntry(Outcome.ACCEPTED, 1L)
                .containsEntry(Outcome.REJECTED, 1L).containsEntry(Outcome.COSMETIC, 1L);
        assertThat(reviews.recent("acme", 10)).hasSize(3);
        assertThat(reviews.recent("globex", 10)).isEmpty();
    }

    @Test
    void remembersTheLatestTextOfAVersion() {
        texts.remember("acme", "ver_t", "doc_1", URI.create("s3://recanta-anonymized/a"));
        texts.remember("acme", "ver_t", "doc_1", URI.create("s3://recanta-anonymized/b"));

        assertThat(texts.find("acme", "ver_t")).contains(URI.create("s3://recanta-anonymized/b"));
        assertThat(texts.find("globex", "ver_t")).isEmpty();
    }
}
