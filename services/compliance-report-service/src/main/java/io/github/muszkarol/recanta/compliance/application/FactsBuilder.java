package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.Facts;
import io.github.muszkarol.recanta.compliance.domain.Measures;
import java.util.function.Function;

/** Computes the facts of a report from the recall, its reach snapshot and its timeline. */
public class FactsBuilder {

    public sealed interface Outcome {}

    public record Ready(Facts facts) implements Outcome {}

    /** The reach is not computed yet; try again later. */
    public record NotReady(String why) implements Outcome {}

    public record NotApplicable(String why) implements Outcome {}

    private final CompliancePorts.RecallSource recalls;
    private final CompliancePorts.ImpactSource impacts;
    private final CompliancePorts.TimelineStore timeline;
    private final Function<String, String> dpoContact;

    public FactsBuilder(CompliancePorts.RecallSource recalls, CompliancePorts.ImpactSource impacts,
            CompliancePorts.TimelineStore timeline, Function<String, String> dpoContact) {
        this.recalls = recalls;
        this.impacts = impacts;
        this.timeline = timeline;
        this.dpoContact = dpoContact;
    }

    public Outcome build(String tenantId, String recallId) {
        var recall = recalls.recall(tenantId, recallId);
        if ("CANCELLED".equals(recall.status()) && recall.impactId() == null) {
            return new NotApplicable("Recall cancelled before its reach was computed");
        }
        if (recall.impactId() == null) {
            return new NotReady("Reach not computed yet");
        }
        var impact = impacts.impact(tenantId, recall.impactId());
        var s = impact.summary();
        var facts = new Facts(recall.recallId(), recall.type(), recall.severity(), recall.reason(), recall.status(),
                recall.openedAt(), recall.awarenessAt(), recall.awarenessAt().plus(BreachReport.NOTIFICATION_WINDOW),
                impact.impactId(), impact.hash(), s.dataSubjects(), s.dataCategories(), s.requests() + s.answers(),
                s.agents(), s.users(), s.external(), s.answers(), s.citedAnswers(), s.truncated(),
                dpoContact.apply(tenantId), Measures.of(timeline.timeline(tenantId, recallId)));
        return facts.personalData() ? new Ready(facts) : new NotApplicable("No personal data in the reach");
    }
}
