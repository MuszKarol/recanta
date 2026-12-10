package io.github.muszkarol.recanta.commons.events;

import java.util.regex.Pattern;

/** Kafka topic names follow {@code recanta.<domain>.<event>.v<n>}. */
public final class Topics {

    private static final Pattern SEGMENT = Pattern.compile("[a-z][a-z0-9_]*");

    public static final String DOCUMENT_UPLOADED = name("curation", "document_uploaded");
    public static final String DOCUMENT_EXTRACTED = name("curation", "document_extracted");
    public static final String DOCUMENT_PII_PROCESSED = name("curation", "document_pii_processed");
    public static final String DOCUMENT_APPROVED = name("curation", "document_approved");
    public static final String VERSION_PUBLISHED = name("curation", "version_published");
    public static final String VERSION_INDEXED = name("curation", "version_indexed");
    public static final String KNOWLEDGE_USAGE = name("trace", "knowledge_usage");
    public static final String ANSWER_REPORTED = name("trace", "answer_reported");
    public static final String GRANT_CHANGED = name("access", "grant_changed");
    public static final String RECALL_OPENED = name("recall", "recall_opened");
    public static final String RECALL_APPROVED = name("recall", "recall_approved");
    public static final String KNOWLEDGE_RECALLED = name("recall", "knowledge_recalled");
    public static final String RECALL_CLOSED = name("recall", "recall_closed");
    public static final String REVOCATION_ISSUED = name("recall", "revocation_issued");
    public static final String REVOCATION_ACKED = name("recall", "revocation_acked");
    public static final String AUDIT = name("audit", "event");

    private Topics() {}

    public static String name(String domain, String event) {
        return name(domain, event, 1);
    }

    public static String name(String domain, String event, int version) {
        if (!SEGMENT.matcher(domain).matches() || !SEGMENT.matcher(event).matches() || version < 1) {
            throw new IllegalArgumentException("Invalid topic segments: " + domain + "/" + event + "/" + version);
        }
        return "recanta." + domain + "." + event + ".v" + version;
    }
}
