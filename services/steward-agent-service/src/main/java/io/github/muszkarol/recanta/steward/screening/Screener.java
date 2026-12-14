package io.github.muszkarol.recanta.steward.screening;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentScreened;
import io.github.muszkarol.recanta.contracts.model.PiiSpan;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Second PII pass and metadata suggestions for each anonymized version. Every outcome, failures included, ends in a
 * {@link DocumentScreened} event, so the pipeline never waits on the model: an incomplete screening sends the version
 * to a human. Findings are kept only where their text occurs outside a pseudonym, and leave as offsets and counts.
 */
public class Screener {

    private static final Logger log = LoggerFactory.getLogger(Screener.class);
    private static final Pattern PSEUDONYM = Pattern.compile("\\[[A-Z_]+:[^\\]\\s]+]");

    /**
     * @param windowChars   characters per PII call; windows overlap a little so findings on a border are seen
     * @param maxWindows    windows per version; a longer text is screened in part and goes to a human
     * @param metadataChars characters from the start of the text used for metadata
     * @param maxSpans      spans carried in the event; counts stay complete
     */
    public record Settings(int windowChars, int maxWindows, int metadataChars, int maxSpans) {

        public Settings {
            windowChars = windowChars <= 0 ? 6000 : windowChars;
            maxWindows = maxWindows <= 0 ? 20 : maxWindows;
            metadataChars = metadataChars <= 0 ? 4000 : metadataChars;
            maxSpans = maxSpans <= 0 ? 200 : maxSpans;
        }
    }

    private final ObjectStorage storage;
    private final ScreeningModel model;
    private final DomainEventPublisher events;
    private final AuditClient audit;
    private final TransactionOperations tx;
    private final Settings settings;
    private final Clock clock;

    public Screener(ObjectStorage storage, ScreeningModel model, DomainEventPublisher events, AuditClient audit,
            TransactionOperations tx, Settings settings, Clock clock) {
        this.storage = storage;
        this.model = model;
        this.events = events;
        this.audit = audit;
        this.tx = tx;
        this.settings = settings;
        this.clock = clock;
    }

    public DocumentScreened on(DocumentPiiProcessed e) {
        DocumentScreened result = screen(e);
        tx.executeWithoutResult(status -> events.publish(Topics.DOCUMENT_SCREENED,
                EventEnvelope.of("document.screened", e.tenantId(), null, result, result.screenedAt())));
        Map<String, String> attributes = new TreeMap<>();
        result.residualPii().forEach((type, count) -> attributes.put("pii." + type, Integer.toString(count)));
        attributes.put("screened", Boolean.toString(result.screened()));
        if (result.suggestedClassification() != null) {
            attributes.put("suggestedClassification", result.suggestedClassification().toString());
        }
        audit.record(new AuditEvent(result.screenedAt(), e.tenantId(), "SYSTEM", "steward-agent",
                "document.screened", "document_version", e.versionId(), result.screened() ? "OK" : "INCOMPLETE",
                null, attributes));
        return result;
    }

    DocumentScreened screen(DocumentPiiProcessed e) {
        String text;
        try {
            text = new String(storage.get(URI.create(e.anonymizedObjectUri())), StandardCharsets.UTF_8);
        } catch (RuntimeException ex) {
            log.warn("Version {} could not be read for screening", e.versionId(), ex);
            return incomplete(e, "The anonymized text could not be read", Map.of(), List.of());
        }
        List<int[]> pseudonyms = pseudonyms(text);
        List<int[]> windows = windows(text.length());
        boolean partial = windows.size() > settings.maxWindows();
        Set<PiiSpan> spans = new LinkedHashSet<>();
        try {
            for (int[] w : windows.subList(0, Math.min(windows.size(), settings.maxWindows()))) {
                for (ScreeningModel.Finding f : model.residualPii(e.tenantId(), text.substring(w[0], w[1]))) {
                    locate(text, f, w, pseudonyms, spans);
                }
            }
        } catch (ScreeningModel.ModelFailure ex) {
            log.warn("Second PII pass of version {} failed: {}", e.versionId(), ex.getMessage());
            return incomplete(e, "Second PII pass failed: " + ex.getMessage(), count(spans), cap(spans));
        }
        ScreeningModel.Metadata metadata = metadata(e, text);
        String note = partial ? "Only the first " + settings.maxWindows() + " of " + windows.size()
                + " parts were screened" : null;
        return new DocumentScreened(e.tenantId(), e.documentId(), e.versionId(), e.anonymizedObjectUri(),
                e.suspiciousInstructions(), !partial, note, count(spans), cap(spans), metadata.summary(),
                metadata.keywords(), metadata.language(), metadata.classification(), clock.instant());
    }

    /** Metadata is advice for the reviewer, so a failure leaves it empty instead of stopping the version. */
    private ScreeningModel.Metadata metadata(DocumentPiiProcessed e, String text) {
        try {
            return model.metadata(e.tenantId(), text.substring(0, Math.min(text.length(), settings.metadataChars())));
        } catch (ScreeningModel.ModelFailure ex) {
            log.warn("No metadata suggested for version {}: {}", e.versionId(), ex.getMessage());
            return new ScreeningModel.Metadata(null, List.of(), null, null);
        }
    }

    private DocumentScreened incomplete(DocumentPiiProcessed e, String note, Map<String, Integer> counts,
            List<PiiSpan> spans) {
        return new DocumentScreened(e.tenantId(), e.documentId(), e.versionId(), e.anonymizedObjectUri(),
                e.suspiciousInstructions(), false, note, counts, spans, null, List.of(), null, null,
                clock.instant());
    }

    private List<int[]> windows(int length) {
        int overlap = Math.min(200, settings.windowChars() / 10);
        List<int[]> out = new ArrayList<>();
        for (int start = 0; start < length; start += settings.windowChars() - overlap) {
            out.add(new int[] {start, Math.min(length, start + settings.windowChars())});
            if (start + settings.windowChars() >= length) {
                break;
            }
        }
        return out;
    }

    private static List<int[]> pseudonyms(String text) {
        List<int[]> out = new ArrayList<>();
        Matcher m = PSEUDONYM.matcher(text);
        while (m.find()) {
            out.add(new int[] {m.start(), m.end()});
        }
        return out;
    }

    private static void locate(String text, ScreeningModel.Finding f, int[] window, List<int[]> pseudonyms,
            Set<PiiSpan> spans) {
        int from = window[0];
        while (true) {
            int at = text.indexOf(f.text(), from);
            if (at < 0 || at + f.text().length() > window[1]) {
                return;
            }
            int end = at + f.text().length();
            if (!inside(at, end, pseudonyms)) {
                spans.add(new PiiSpan(at, end, f.type()));
            }
            from = at + 1;
        }
    }

    private static boolean inside(int start, int end, List<int[]> ranges) {
        for (int[] r : ranges) {
            if (start < r[1] && end > r[0]) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, Integer> count(Set<PiiSpan> spans) {
        Map<String, Integer> counts = new HashMap<>();
        spans.forEach(s -> counts.merge(s.type(), 1, Integer::sum));
        return counts;
    }

    private List<PiiSpan> cap(Set<PiiSpan> spans) {
        return spans.stream().sorted(Comparator.comparingInt(PiiSpan::start)).limit(settings.maxSpans()).toList();
    }
}
