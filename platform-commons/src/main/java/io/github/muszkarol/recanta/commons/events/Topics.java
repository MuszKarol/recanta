package io.github.muszkarol.recanta.commons.events;

import java.util.regex.Pattern;

/** Kafka topic names follow {@code recanta.<domain>.<event>.v<n>}. */
public final class Topics {

    private static final Pattern SEGMENT = Pattern.compile("[a-z][a-z0-9_]*");

    public static final String DOCUMENT_UPLOADED = "recanta.curation.document_uploaded.v1";
    public static final String DOCUMENT_EXTRACTED = "recanta.curation.document_extracted.v1";
    public static final String DOCUMENT_EXTRACTION_FAILED = "recanta.curation.document_extraction_failed.v1";
    public static final String DOCUMENT_CLEANED = "recanta.curation.document_cleaned.v1";
    public static final String DOCUMENT_PII_PROCESSED = "recanta.curation.document_pii_processed.v1";
    public static final String DOCUMENT_SCREENED = "recanta.curation.document_screened.v1";
    public static final String DOCUMENT_APPROVED = "recanta.curation.document_approved.v1";
    public static final String VERSION_PUBLISHED = "recanta.curation.version_published.v1";
    public static final String SPACE_STATUS_CHANGED = "recanta.curation.space_status_changed.v1";
    public static final String VERSION_INDEXED = "recanta.curation.version_indexed.v1";
    public static final String ANSWER_REINGESTED = "recanta.curation.answer_reingested.v1";
    public static final String KNOWLEDGE_USAGE = "recanta.trace.knowledge_usage.v1";
    public static final String ANSWER_REPORTED = "recanta.trace.answer_reported.v1";
    public static final String GRANT_CHANGED = "recanta.access.grant_changed.v1";
    public static final String AGENT_CHANGED = "recanta.access.agent_changed.v1";
    public static final String RECALL_OPENED = "recanta.recall.recall_opened.v1";
    public static final String RECALL_APPROVED = "recanta.recall.recall_approved.v1";
    public static final String KNOWLEDGE_RECALLED = "recanta.recall.knowledge_recalled.v1";
    public static final String RECALL_CLOSED = "recanta.recall.recall_closed.v1";
    public static final String REMEDIATION_PROPOSED = "recanta.recall.remediation_proposed.v1";
    public static final String REMEDIATION_APPROVED = "recanta.recall.remediation_approved.v1";
    public static final String REVOCATION_ISSUED = "recanta.recall.revocation_issued.v1";
    public static final String REVOCATION_ACKED = "recanta.recall.revocation_acked.v1";
    public static final String REVOCATION_OVERDUE = "recanta.recall.revocation_overdue.v1";
    public static final String REVOCATION_DELIVERY_FAILED = "recanta.recall.revocation_delivery_failed.v1";
    public static final String NOTIFICATION_REQUESTED = "recanta.notification.requested.v1";
    public static final String NOTIFICATION_SENT = "recanta.notification.sent.v1";
    public static final String NOTIFICATION_FAILED = "recanta.notification.failed.v1";
    public static final String NOTIFICATION_READ = "recanta.notification.read.v1";
    public static final String BREACH_REPORT_DRAFTED = "recanta.compliance.breach_report_drafted.v1";
    public static final String BREACH_REPORT_DECIDED = "recanta.compliance.breach_report_decided.v1";
    public static final String REVIEW_REQUESTED = "recanta.review.review_requested.v1";
    public static final String REVIEW_DECISION_MADE = "recanta.review.decision_made.v1";
    public static final String REVIEW_STATE_CHANGED = "recanta.review.state_changed.v1";
    public static final String AUDIT = "recanta.audit.event.v1";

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
