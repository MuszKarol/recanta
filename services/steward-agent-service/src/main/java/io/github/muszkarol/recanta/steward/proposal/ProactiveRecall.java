package io.github.muszkarol.recanta.steward.proposal;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.steward.classify.ChangeClassifier;
import io.github.muszkarol.recanta.steward.classify.Reason;
import io.github.muszkarol.recanta.steward.classify.Verdict;
import io.github.muszkarol.recanta.steward.diff.Change;
import io.github.muszkarol.recanta.steward.diff.SentenceDiff;
import io.github.muszkarol.recanta.steward.text.VersionTexts;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * When a version replaces another, decides whether the content changed materially and, if answers cited the old
 * version, opens an OUTDATED recall. The recall waits for review like any other: nothing is contained until a
 * steward approves it.
 */
public class ProactiveRecall {

    private static final Logger LOG = LoggerFactory.getLogger(ProactiveRecall.class);
    private static final int MAX_REASON = 1000;

    private final VersionTexts texts;
    private final ObjectStorage storage;
    private final ChangeClassifier classifier;
    private final ReachClient reach;
    private final RecallClient recalls;
    private final ChangeReviews reviews;
    private final Duration window;
    private final Clock clock;

    public ProactiveRecall(VersionTexts texts, ObjectStorage storage, ChangeClassifier classifier, ReachClient reach,
            RecallClient recalls, ChangeReviews reviews, Duration window, Clock clock) {
        this.texts = texts;
        this.storage = storage;
        this.classifier = classifier;
        this.reach = reach;
        this.recalls = recalls;
        this.reviews = reviews;
        this.window = window;
        this.clock = clock;
    }

    public void onPublished(VersionPublished e) {
        String previous = e.previousVersionId();
        if (previous == null || reviews.find(e.tenantId(), e.versionId()).isPresent()) {
            return;
        }
        Optional<URI> oldText = texts.find(e.tenantId(), previous);
        Optional<URI> newText = texts.find(e.tenantId(), e.versionId());
        if (oldText.isEmpty() || newText.isEmpty()) {
            LOG.warn("No text for {} or {}; change not reviewed", previous, e.versionId());
            save(e, 0, Set.of(), "Text of a version is not known", Outcome.SKIPPED, null, null);
            return;
        }
        List<Change> changes = SentenceDiff.diff(read(oldText.get()), read(newText.get()));
        if (changes.isEmpty()) {
            save(e, 0, Set.of(), "No text changed", Outcome.UNCHANGED, null, null);
            return;
        }
        Verdict verdict = classifier.classify(e.tenantId(), Classification.ofLevel(e.classification()), changes);
        if (!verdict.material()) {
            save(e, changes.size(), verdict.reasons(), verdict.justification(), Outcome.COSMETIC, null, null);
            return;
        }
        Instant from = clock.instant().minus(window);
        Reach r = reach.reach(e.tenantId(), previous, from);
        if (r.cited() == 0) {
            save(e, changes.size(), verdict.reasons(), verdict.justification(), Outcome.NO_REACH, null, r.impactId());
            return;
        }
        Severity severity = r.delivered() > 0 || r.external() > 0 ? Severity.MEDIUM : Severity.LOW;
        String reason = "Proposed by steward-agent: version " + e.versionId() + " changed " + previous
                + " materially. " + verdict.justification();
        String recallId = recalls.openOutdated(e.tenantId(), previous, e.versionId(), severity,
                reason.length() > MAX_REASON ? reason.substring(0, MAX_REASON) : reason, from);
        LOG.info("Proposed recall {} of {} ({} parties cited it)", recallId, previous, r.cited());
        save(e, changes.size(), verdict.reasons(), verdict.justification(), Outcome.PROPOSED, recallId, r.impactId());
    }

    private void save(VersionPublished e, int changes, Set<Reason> reasons, String justification, Outcome outcome,
            @Nullable String recallId, @Nullable String impactId) {
        reviews.save(new ChangeReview(e.tenantId(), e.versionId(), e.previousVersionId(), e.documentId(), changes,
                reasons, justification, outcome, recallId, impactId, clock.instant(), null));
    }

    private String read(URI uri) {
        return new String(storage.get(uri), StandardCharsets.UTF_8);
    }
}
