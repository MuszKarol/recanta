package io.github.muszkarol.recanta.notifications.domain;

import io.github.muszkarol.recanta.notifications.domain.NotificationException.Code;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Subject and body with {@code {{name}}} placeholders. Only known placeholders are allowed, and the body must carry
 * the read link, because a notification without a way to confirm reading cannot stop its reminder.
 */
public record TemplateText(String subject, String body) {

    public static final String READ_LINK = "readLink";
    public static final Set<String> PLACEHOLDERS = Set.of("recallId", "reason", "answers", "replacement",
            "openedAt", "severity", READ_LINK);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([A-Za-z]+)\\s*}}");
    private static final int MAX_SUBJECT = 200;
    private static final int MAX_BODY = 10_000;

    public TemplateText {
        subject = subject == null ? "" : subject.strip();
        body = body == null ? "" : body.strip();
        if (subject.isEmpty() || subject.length() > MAX_SUBJECT || subject.contains("\n")) {
            throw invalid("Subject must be one line of 1 to " + MAX_SUBJECT + " characters");
        }
        if (body.isEmpty() || body.length() > MAX_BODY) {
            throw invalid("Body must have 1 to " + MAX_BODY + " characters");
        }
        check(subject);
        check(body);
        if (!PLACEHOLDER.matcher(body).results().anyMatch(m -> m.group(1).equals(READ_LINK))) {
            throw invalid("Body must contain {{" + READ_LINK + "}}");
        }
    }

    /** Missing values render as "-", so a template never shows a raw placeholder. */
    public Message render(Map<String, String> values, String readLink, boolean reminder) {
        String subjectLine = fill(subject, values, readLink);
        return new Message(reminder ? "Reminder: " + subjectLine : subjectLine, fill(body, values, readLink),
                readLink);
    }

    private static String fill(String text, Map<String, String> values, String readLink) {
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String name = m.group(1);
            String value = name.equals(READ_LINK) ? readLink : values.getOrDefault(name, "-");
            m.appendReplacement(out, Matcher.quoteReplacement(value == null || value.isBlank() ? "-" : value));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static void check(String text) {
        PLACEHOLDER.matcher(text).results().map(r -> r.group(1)).filter(n -> !PLACEHOLDERS.contains(n)).findFirst()
                .ifPresent(n -> {
                    throw invalid("Unknown placeholder {{" + n + "}}");
                });
    }

    private static NotificationException invalid(String message) {
        return new NotificationException(Code.INVALID, message);
    }
}
