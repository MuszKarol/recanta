package io.github.muszkarol.recanta.privacy.processing;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.privacy.detection.InjectionDetector;
import io.github.muszkarol.recanta.privacy.detection.PiiAnalyzer;
import io.github.muszkarol.recanta.privacy.detection.PiiFinding;
import io.github.muszkarol.recanta.privacy.pseudonym.PseudonymStore;
import io.github.muszkarol.recanta.privacy.pseudonym.PseudonymStore.Pseudonym;
import io.github.muszkarol.recanta.privacy.pseudonym.ValueVault;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/** Detects PII, writes the pseudonymized artifact and reports counts for review and GDPR reach. */
public class PiiProcessingService {

    private final ObjectStorage storage;
    private final PiiAnalyzer analyzer;
    private final InjectionDetector injections;
    private final Anonymizer anonymizer;
    private final ValueVault vault;
    private final PseudonymStore pseudonyms;
    private final ProcessingStore results;
    private final DomainEventPublisher events;
    private final String anonymizedBucket;
    private final Clock clock;

    public PiiProcessingService(ObjectStorage storage, PiiAnalyzer analyzer, InjectionDetector injections,
            Anonymizer anonymizer, ValueVault vault, PseudonymStore pseudonyms, ProcessingStore results,
            DomainEventPublisher events, String anonymizedBucket, Clock clock) {
        this.storage = storage;
        this.analyzer = analyzer;
        this.injections = injections;
        this.anonymizer = anonymizer;
        this.vault = vault;
        this.pseudonyms = pseudonyms;
        this.results = results;
        this.events = events;
        this.anonymizedBucket = anonymizedBucket;
        this.clock = clock;
    }

    @Transactional
    public void process(DocumentExtracted e) {
        if (results.isProcessed(e.tenantId(), e.versionId())) {
            return;
        }
        String text = new String(storage.get(URI.create(e.textObjectUri())), StandardCharsets.UTF_8);
        String language = e.language() == null ? "pl" : e.language();
        var findings = analyzer.analyze(text, language);
        var suspicions = injections.scan(text);
        Anonymizer.Output output = anonymizer.pseudonymize(e.tenantId(), text, findings);

        for (int i = 0; i < output.applied().size(); i++) {
            AppliedFinding f = output.applied().get(i);
            pseudonyms.saveIfAbsent(new Pseudonym(f.token(), e.tenantId(), f.type(),
                    vault.encrypt(e.tenantId(), output.originals().get(i))));
        }
        Instant now = clock.instant();
        String key = e.tenantId() + "/" + e.documentId() + "/" + e.versionId() + ".txt";
        URI anonymized = storage.put(anonymizedBucket, key, output.text().getBytes(StandardCharsets.UTF_8),
                "text/plain; charset=utf-8");
        int subjects = (int) output.applied().stream()
                .filter(f -> f.type().identifiesPerson())
                .map(AppliedFinding::token)
                .distinct()
                .count();
        results.save(new ProcessingResult(e.tenantId(), e.documentId(), e.versionId(), anonymized, output.applied(),
                suspicions, subjects, now));

        Map<String, Integer> byType = findings.stream().collect(Collectors.groupingBy(
                (PiiFinding f) -> f.type().name(), TreeMap::new, Collectors.summingInt(f -> 1)));
        var payload = new DocumentPiiProcessed(e.tenantId(), e.documentId(), e.versionId(), anonymized.toString(),
                byType, subjects, suspicions.size(), now);
        events.publish(Topics.DOCUMENT_PII_PROCESSED,
                EventEnvelope.of("document.pii_processed", e.tenantId(), null, payload, now));
    }
}
