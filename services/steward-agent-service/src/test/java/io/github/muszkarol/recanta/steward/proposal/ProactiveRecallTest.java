package io.github.muszkarol.recanta.steward.proposal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.steward.classify.ChangeClassifier;
import io.github.muszkarol.recanta.steward.classify.ModelJudge;
import io.github.muszkarol.recanta.steward.classify.Reason;
import io.github.muszkarol.recanta.steward.text.VersionTexts;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ProactiveRecallTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");
    private static final String POLICY = "Klient może zwrócić towar w ciągu 30 dni. Koszt odesłania ponosi klient.";

    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final Map<String, URI> texts = new HashMap<>();
    private final Map<String, ChangeReview> reviews = new LinkedHashMap<>();
    private final List<String> opened = new ArrayList<>();
    private final List<Instant> reachFrom = new ArrayList<>();
    private Reach reach = new Reach("imp_1", 3, 0, 0);
    private ModelJudge.@Nullable Judgement modelAnswer = new ModelJudge.Judgement(false, "Same meaning");

    private final VersionTexts versionTexts = new VersionTexts() {
        @Override
        public void remember(String tenantId, String versionId, String documentId, URI text) {
            texts.put(versionId, text);
        }

        @Override
        public Optional<URI> find(String tenantId, String versionId) {
            return Optional.ofNullable(texts.get(versionId));
        }
    };

    private final ChangeReviews store = new ChangeReviews() {
        @Override
        public Optional<ChangeReview> find(String tenantId, String versionId) {
            return Optional.ofNullable(reviews.get(versionId));
        }

        @Override
        public void save(ChangeReview review) {
            reviews.putIfAbsent(review.versionId(), review);
        }

        @Override
        public boolean decide(String tenantId, String recallId, Outcome outcome, Instant at) {
            return false;
        }

        @Override
        public List<ChangeReview> recent(String tenantId, int limit) {
            return List.copyOf(reviews.values());
        }

        @Override
        public Map<Outcome, Long> countByOutcome(String tenantId) {
            return new EnumMap<>(Outcome.class);
        }
    };

    private final ProactiveRecall proactive = new ProactiveRecall(versionTexts, storage,
            new ChangeClassifier((tenant, classification, changes) -> {
                if (modelAnswer == null) {
                    throw new ModelJudge.ModelUnavailableException("down", null);
                }
                return modelAnswer;
            }, 20),
            (tenant, version, from) -> {
                reachFrom.add(from);
                return reach;
            },
            (tenant, oldVersion, newVersion, severity, reason, from) -> {
                opened.add(oldVersion + ">" + newVersion + ":" + severity + ":" + reason);
                return "rcl_" + opened.size();
            },
            store, Duration.ofDays(90), Clock.fixed(T0, ZoneOffset.UTC));

    private void text(String versionId, String text) {
        texts.put(versionId, storage.put("recanta-anonymized", "acme/doc_1/" + versionId + ".txt",
                text.getBytes(StandardCharsets.UTF_8), "text/plain"));
    }

    private void publish(String previous) {
        proactive.onPublished(new VersionPublished("acme", "spc_1", "doc_1", "ver_2", previous, 1, T0));
    }

    @Test
    void materialChangeWithReachOpensARecall() {
        text("ver_1", POLICY);
        text("ver_2", POLICY.replace("30 dni", "14 dni"));

        publish("ver_1");

        assertThat(opened).singleElement().asString().startsWith("ver_1>ver_2:LOW:Proposed by steward-agent");
        assertThat(reachFrom).containsExactly(T0.minus(Duration.ofDays(90)));
        ChangeReview review = reviews.get("ver_2");
        assertThat(review.outcome()).isEqualTo(Outcome.PROPOSED);
        assertThat(review.recallId()).isEqualTo("rcl_1");
        assertThat(review.reasons()).containsExactly(Reason.NUMBERS);
    }

    @Test
    void answersThatReachedPeopleRaiseSeverity() {
        reach = new Reach("imp_1", 5, 2, 0);
        text("ver_1", POLICY);
        text("ver_2", POLICY.replace("może", "nie może"));

        publish("ver_1");

        assertThat(opened).singleElement().asString().contains(":" + Severity.MEDIUM + ":");
    }

    @Test
    void materialChangeNobodyCitedIsOnlyRecorded() {
        reach = new Reach("imp_1", 0, 0, 0);
        text("ver_1", POLICY);
        text("ver_2", POLICY.replace("30 dni", "14 dni"));

        publish("ver_1");

        assertThat(opened).isEmpty();
        assertThat(reviews.get("ver_2").outcome()).isEqualTo(Outcome.NO_REACH);
        assertThat(reviews.get("ver_2").impactId()).isEqualTo("imp_1");
    }

    @Test
    void cosmeticChangeAsksNoReach() {
        text("ver_1", POLICY);
        text("ver_2", POLICY.replace("Koszt odesłania ponosi klient.", "Za odesłanie płaci kupujący."));

        publish("ver_1");

        assertThat(reachFrom).isEmpty();
        assertThat(reviews.get("ver_2").outcome()).isEqualTo(Outcome.COSMETIC);
        assertThat(reviews.get("ver_2").justification()).isEqualTo("Same meaning");
    }

    @Test
    void unassessedRewordingIsProposed() {
        modelAnswer = null;
        text("ver_1", POLICY);
        text("ver_2", POLICY.replace("Koszt odesłania ponosi klient.", "Za odesłanie płaci kupujący."));

        publish("ver_1");

        assertThat(reviews.get("ver_2").reasons()).containsExactly(Reason.UNASSESSED);
        assertThat(opened).hasSize(1);
    }

    @Test
    void firstVersionAndRedeliveryDoNothing() {
        text("ver_1", POLICY);
        text("ver_2", POLICY.replace("30 dni", "14 dni"));

        publish(null);
        publish("ver_1");
        publish("ver_1");

        assertThat(opened).hasSize(1);
        assertThat(reviews).hasSize(1);
    }

    @Test
    void unknownTextIsSkipped() {
        text("ver_2", POLICY);

        publish("ver_1");

        assertThat(reviews.get("ver_2").outcome()).isEqualTo(Outcome.SKIPPED);
    }
}
