package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.Recall;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Notification text per recall type. A template's first line is {@code Subject: ...}; placeholders are written
 * as {@code {{name}}}. The steward sees a rendered sample before anything is sent.
 */
public class NotificationTemplates {

    public record Message(String subject, String body) {}

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);

    private final Function<RecallType, String> source;

    /** @param source template text for a recall type */
    public NotificationTemplates(Function<RecallType, String> source) {
        this.source = source;
    }

    /** Values a template may use, apart from the read link, which only the sender knows. */
    public static Map<String, String> values(Recall recall, Notification n) {
        return Map.of(
                "recallId", recall.recallId(),
                "reason", recall.reason(),
                "answers", String.join(", ", n.answerIds()),
                "replacement", recall.replacementVersionId() == null ? "-" : recall.replacementVersionId(),
                "openedAt", DATE.format(recall.openedAt()),
                "severity", recall.severity().name());
    }

    public Message render(Recall recall, Notification n, String readLink) {
        Map<String, String> values = new HashMap<>(values(recall, n));
        values.put("readLink", readLink);
        String text = source.apply(recall.type());
        for (var e : values.entrySet()) {
            text = text.replace("{{" + e.getKey() + "}}", e.getValue());
        }
        int newline = text.indexOf('\n');
        String first = newline < 0 ? text : text.substring(0, newline);
        if (!first.startsWith("Subject:")) {
            throw new IllegalStateException("Template for " + recall.type() + " has no subject line");
        }
        return new Message(first.substring("Subject:".length()).trim(), text.substring(newline + 1).strip());
    }
}
