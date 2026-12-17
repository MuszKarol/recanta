package io.github.muszkarol.recanta.notifications.domain;

import io.github.muszkarol.recanta.contracts.model.NotificationKind;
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
    public static final String CORRECTIONS = "corrections";
    public static final Set<String> PLACEHOLDERS = Set.of("recallId", "reason", "answers", "replacement",
            "openedAt", "severity", CORRECTIONS, READ_LINK);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([A-Za-z]+)\\s*}}");
    /** A value with a line break must not add a header line to an email subject. */
    private static final Pattern LINE_BREAKS = Pattern.compile("[\\p{Cc}\\u2028\\u2029]+");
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
        if (!uses(body, READ_LINK)) {
            throw invalid("Body must contain {{" + READ_LINK + "}}");
        }
    }

    /**
     * Missing values render as "-", so a template never shows a raw placeholder. A correction whose template does
     * not place the corrected answers gets them after the body.
     */
    public Message render(Map<String, String> values, String readLink, NotificationKind kind) {
        String subjectLine = fill(subject, values, readLink);
        String text = fill(body, values, readLink);
        String corrections = values.get(CORRECTIONS);
        if (kind == NotificationKind.CORRECTION && corrections != null && !corrections.isBlank()
                && !uses(body, CORRECTIONS)) {
            text = text + "\n\nCorrected answers:\n" + corrections;
        }
        String prefix = switch (kind) {
            case INITIAL -> "";
            case REMINDER -> "Reminder: ";
            case CORRECTION -> "Correction: ";
        };
        return new Message(LINE_BREAKS.matcher(prefix + subjectLine).replaceAll(" "), text, readLink);
    }

    private static boolean uses(String text, String placeholder) {
        return PLACEHOLDER.matcher(text).results().anyMatch(m -> m.group(1).equals(placeholder));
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
