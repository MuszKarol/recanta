package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @param ackDeadlines  how long agents have to acknowledge a revocation, by severity
 * @param reminderAfter when unread notifications get one reminder
 * @param dpoEmail      address that gets GDPR clock reminders; none when empty
 * @param publicUrl     base URL for read-confirmation links
 */
public record RecallSettings(Map<Severity, Duration> ackDeadlines, Duration reminderAfter, @Nullable String dpoEmail,
        String publicUrl) {

    public RecallSettings {
        Map<Severity, Duration> all = new EnumMap<>(Map.of(Severity.LOW, Duration.ofHours(72),
                Severity.MEDIUM, Duration.ofHours(24), Severity.HIGH, Duration.ofHours(8),
                Severity.CRITICAL, Duration.ofHours(4)));
        if (ackDeadlines != null) {
            all.putAll(ackDeadlines);
        }
        ackDeadlines = Map.copyOf(all);
        reminderAfter = reminderAfter == null ? Duration.ofHours(48) : reminderAfter;
        dpoEmail = dpoEmail == null || dpoEmail.isBlank() ? null : dpoEmail;
    }

    public Duration ackDeadline(Severity severity) {
        return ackDeadlines.get(severity);
    }
}
