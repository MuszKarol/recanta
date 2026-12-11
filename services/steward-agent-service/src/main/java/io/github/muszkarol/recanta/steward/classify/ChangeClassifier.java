package io.github.muszkarol.recanta.steward.classify;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.steward.diff.Change;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Hard rules first; the model only sees changes the rules could not decide. */
public class ChangeClassifier {

    private static final Logger LOG = LoggerFactory.getLogger(ChangeClassifier.class);

    private final ModelJudge model;
    private final int maxChangesForModel;

    public ChangeClassifier(ModelJudge model, int maxChangesForModel) {
        this.model = model;
        this.maxChangesForModel = maxChangesForModel;
    }

    public Verdict classify(String tenantId, Classification classification, List<Change> changes) {
        MaterialityRules.Result rules = MaterialityRules.apply(changes);
        if (rules.material()) {
            Set<Reason> reasons = EnumSet.copyOf(rules.reasons());
            reasons.remove(Reason.COSMETIC);
            return new Verdict(true, reasons, "Changed " + reasons.stream().map(r -> r.name().toLowerCase())
                    .sorted().collect(Collectors.joining(", ")) + " in " + changes.size() + " sentence(s)");
        }
        if (rules.undecided().isEmpty()) {
            return new Verdict(false, Set.of(Reason.COSMETIC), "Only case, spacing or punctuation changed");
        }
        List<Change> asked = rules.undecided().subList(0, Math.min(maxChangesForModel, rules.undecided().size()));
        try {
            ModelJudge.Judgement j = model.judge(tenantId, classification, asked);
            return new Verdict(j.material(), Set.of(j.material() ? Reason.MODEL : Reason.COSMETIC), j.justification());
        } catch (ModelJudge.ModelUnavailableException e) {
            LOG.warn("Change of wording left to a person: {}", e.getMessage());
            return new Verdict(true, Set.of(Reason.UNASSESSED),
                    "Wording changed in " + rules.undecided().size() + " sentence(s); no model was available to judge it");
        }
    }
}
