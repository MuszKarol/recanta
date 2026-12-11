package io.github.muszkarol.recanta.cleaning.clean;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

/**
 * Normalizes extracted text into the CLEAN artifact, scores its quality and looks for the same or nearly the same
 * text in other documents of the tenant. Duplicates are reported, not dropped: reviewers decide.
 */
public class CleaningService {

    private static final Logger LOG = LoggerFactory.getLogger(CleaningService.class);
    private static final int MAX_CANDIDATES = 200;

    private final CleaningStore store;
    private final ObjectStorage storage;
    private final DomainEventPublisher events;
    private final String cleanBucket;
    private final int nearDuplicateDistance;
    private final Clock clock;

    public CleaningService(CleaningStore store, ObjectStorage storage, DomainEventPublisher events, String cleanBucket,
            int nearDuplicateDistance, Clock clock) {
        this.store = store;
        this.storage = storage;
        this.events = events;
        this.cleanBucket = cleanBucket;
        this.nearDuplicateDistance = nearDuplicateDistance;
        this.clock = clock;
    }

    @Transactional
    public void clean(DocumentExtracted e) {
        if (store.find(e.tenantId(), e.versionId()).isPresent()) {
            return;
        }
        String raw = new String(storage.get(URI.create(e.textObjectUri())), StandardCharsets.UTF_8);
        TextNormalizer.Normalized normalized = TextNormalizer.normalize(raw, e.pages());
        String text = normalized.text();
        if (normalized.boilerplateLines() > 0) {
            LOG.debug("Removed {} header and footer lines from {}", normalized.boilerplateLines(), e.versionId());
        }
        String sha256 = sha256(text);
        List<String> words = SimHash.words(text);
        Long simHash = words.size() >= SimHash.MIN_WORDS ? SimHash.of(words) : null;

        Optional<String> exact = store.firstWithHash(e.tenantId(), sha256, e.documentId());
        String duplicateOf = exact.orElseGet(() -> nearest(e, simHash));
        var quality = QualityScorer.score(text, e.ocr());

        Instant now = clock.instant();
        String key = e.tenantId() + "/" + e.documentId() + "/" + e.versionId() + ".txt";
        URI clean = storage.put(cleanBucket, key, text.getBytes(StandardCharsets.UTF_8), "text/plain; charset=utf-8");
        store.save(new CleanedVersion(e.tenantId(), e.versionId(), e.documentId(), e.spaceId(), clean, sha256, simHash,
                quality.score(), quality.issues(), duplicateOf, exact.isPresent(), now));
        var payload = new DocumentCleaned(e.tenantId(), e.spaceId(), e.documentId(), e.versionId(), clean.toString(),
                e.language(), text.length(), quality.score(),
                quality.issues().stream().map(Enum::name).sorted().toList(), duplicateOf, exact.isPresent(), now);
        events.publish(Topics.DOCUMENT_CLEANED, EventEnvelope.of("document.cleaned", e.tenantId(), null, payload, now));
    }

    private @Nullable String nearest(DocumentExtracted e, @Nullable Long simHash) {
        if (simHash == null) {
            return null;
        }
        return store.sharingBand(e.tenantId(), simHash, e.documentId(), MAX_CANDIDATES).stream()
                .filter(c -> SimHash.distance(c.simHash(), simHash) <= nearDuplicateDistance)
                .min(Comparator.comparingInt(c -> SimHash.distance(c.simHash(), simHash)))
                .map(CleaningStore.Candidate::versionId)
                .orElse(null);
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
