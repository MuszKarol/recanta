package io.github.muszkarol.recanta.compliance.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Summarizes a recall timeline into the measures of a report: one line per kind of step, with counts, so a report
 * stays readable with thousands of revocations. The full timeline goes into the evidence package.
 */
public final class Measures {

    private Measures() {}

    public static List<Measure> of(List<TimelineEntry> timeline) {
        List<TimelineEntry> sorted = timeline.stream().sorted(Comparator.comparing(TimelineEntry::at)).toList();
        List<Measure> out = new ArrayList<>();
        first(sorted, TimelineKind.RECALL_OPENED).ifPresent(e -> out.add(new Measure(e.at(),
                "Recall opened by " + e.actorId() + ": " + e.details().getOrDefault("reason", "-"))));
        List<TimelineEntry> approvals = of(sorted, TimelineKind.RECALL_APPROVED);
        if (!approvals.isEmpty()) {
            TimelineEntry last = approvals.getLast();
            out.add(new Measure(last.at(), "Recall approved by " + last.actorId()));
        }
        for (TimelineEntry e : of(sorted, TimelineKind.KNOWLEDGE_CONTAINED)) {
            String spaces = "true".equals(e.details().get("freezeSpaces"))
                    ? "; spaces " + e.details().getOrDefault("spaceIds", "-") + " frozen" : "";
            out.add(new Measure(e.at(), "Retrieval blocked for " + e.details().getOrDefault("chunks", "0")
                    + " chunks in " + e.details().getOrDefault("versions", "0") + " document versions" + spaces));
        }
        List<TimelineEntry> issued = of(sorted, TimelineKind.REVOCATION_ISSUED);
        if (!issued.isEmpty()) {
            out.add(new Measure(issued.getFirst().at(), "Revocation sent to " + parties(issued)
                    + " agents, removal required by " + latest(issued, "ackDeadline")));
        }
        List<TimelineEntry> acks = of(sorted, TimelineKind.REVOCATION_ACKED);
        if (!acks.isEmpty()) {
            long removed = acks.stream().mapToLong(e -> count(e.details().get("removed")))
                    .sum();
            out.add(new Measure(acks.getLast().at(), parties(acks) + " of "
                    + parties(issued) + " agents confirmed removal of " + removed + " chunks"));
        }
        List<TimelineEntry> sent = of(sorted, TimelineKind.NOTIFICATION_SENT);
        if (!sent.isEmpty()) {
            out.add(new Measure(sent.getFirst().at(), "Notified " + parties(sent)
                    + " recipients of answers built on the data (" + channels(sent) + ")"));
        }
        List<TimelineEntry> reads = of(sorted, TimelineKind.NOTIFICATION_READ);
        if (!reads.isEmpty()) {
            out.add(new Measure(reads.getLast().at(), parties(reads) + " of "
                    + parties(sent) + " recipients confirmed reading the notification"));
        }
        first(sorted, TimelineKind.RECALL_CLOSED).ifPresent(e -> out.add(new Measure(e.at(),
                "Recall " + e.details().getOrDefault("status", "closed").toLowerCase() + " by " + e.actorId()
                        + (e.details().containsKey("reason") ? ": " + e.details().get("reason") : ""))));
        out.sort(Comparator.comparing(Measure::at));
        return List.copyOf(out);
    }

    private static List<TimelineEntry> of(List<TimelineEntry> sorted, TimelineKind kind) {
        return sorted.stream().filter(e -> e.kind() == kind).toList();
    }

    private static Optional<TimelineEntry> first(List<TimelineEntry> sorted, TimelineKind kind) {
        return sorted.stream().filter(e -> e.kind() == kind).findFirst();
    }

    /** Malformed counts in event details count as zero rather than failing the whole report. */
    private static long count(@Nullable String value) {
        if (value == null) {
            return 0;
        }
        try {
            return Math.max(0, Long.parseLong(value.strip()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Agents for revocations, recipients for notifications: the party is kept in the entry's details. */
    private static long parties(List<TimelineEntry> entries) {
        return entries.stream().map(e -> e.details().getOrDefault("party", e.actorId())).distinct().count();
    }

    private static String latest(List<TimelineEntry> entries, String key) {
        return entries.stream().map(e -> e.details().get(key)).filter(v -> v != null).map(Instant::parse)
                .max(Comparator.naturalOrder()).map(Instant::toString).orElse("-");
    }

    private static String channels(List<TimelineEntry> sent) {
        Set<String> names = sent.stream().map(e -> e.details().getOrDefault("channel", "-"))
                .collect(Collectors.toCollection(TreeSet::new));
        return String.join(", ", names);
    }
}
