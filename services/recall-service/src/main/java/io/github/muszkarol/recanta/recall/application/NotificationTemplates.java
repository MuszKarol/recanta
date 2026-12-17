package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.Recall;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Notification text per recall type. A template's first line is {@code Subject: ...}; placeholders are written
 * as {@code {{name}}}. The steward sees a rendered sample before anything is sent.
 */
public class NotificationTemplates {

    public record Message(String subject, String body) {}

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([A-Za-z]+)}}");
    private static final Pattern LINE_BREAKS = Pattern.compile("[\\p{Cc}\\u2028\\u2029]+");

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);

    private final Function<RecallType, String> source;

    /** @param source template text for a recall type */
    public NotificationTemplates(Function<RecallType, String> source) {
        this.source = source;
    }

    public static final String CORRECTIONS = "corrections";

    /** Values a template may use, apart from the read link, which only the sender knows. */
    public static Map<String, String> values(Recall recall, Notification n) {
        return values(recall, n, "-");
    }

    public static Map<String, String> values(Recall recall, Notification n, String corrections) {
        return Map.of(
                CORRECTIONS, corrections,
                "recallId", recall.recallId(),
                "reason", recall.reason(),
                "answers", String.join(", ", n.answerIds()),
                "replacement", recall.replacementVersionId() == null ? "-" : recall.replacementVersionId(),
                "openedAt", DATE.format(recall.openedAt()),
                "severity", recall.severity().name());
    }

    public Message render(Recall recall, Notification n, String readLink) {
        return render(recall, n, readLink, values(recall, n));
    }

    /** A correction: the corrected answers follow the body unless the template places them. */
    public Message correction(Recall recall, Notification n, String readLink, String corrections) {
        Message m = render(recall, n, readLink, values(recall, n, corrections));
        String body = source.apply(recall.type()).contains("{{" + CORRECTIONS + "}}") ? m.body()
                : m.body() + "\n\nCorrected answers:\n" + corrections;
        return new Message("Correction: " + m.subject(), body);
    }

    private Message render(Recall recall, Notification n, String readLink, Map<String, String> templateValues) {
        Map<String, String> values = new HashMap<>(templateValues);
        values.put("readLink", readLink);
        String text = source.apply(recall.type());
        int newline = text.indexOf('\n');
        String first = newline < 0 ? text : text.substring(0, newline);
        if (!first.startsWith("Subject:")) {
            throw new IllegalStateException("Template for " + recall.type() + " has no subject line");
        }
        String subject = fill(first.substring("Subject:".length()), values);
        String body = newline < 0 ? "" : fill(text.substring(newline + 1), values).strip();
        return new Message(LINE_BREAKS.matcher(subject).replaceAll(" ").trim(), body);
    }

    /** One pass, so a value that looks like a placeholder is never expanded. */
    private static String fill(String text, Map<String, String> values) {
        return PLACEHOLDER.matcher(text).replaceAll(m -> Matcher.quoteReplacement(
                values.getOrDefault(m.group(1), m.group())));
    }
}
