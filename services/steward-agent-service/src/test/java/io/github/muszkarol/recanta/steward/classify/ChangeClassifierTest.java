package io.github.muszkarol.recanta.steward.classify;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.steward.diff.Change;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ChangeClassifierTest {

    private static final Change REWORDED = Change.modified("Koszt odesłania ponosi klient.",
            "Za odesłanie płaci kupujący.");

    private final List<List<Change>> asked = new ArrayList<>();

    private ChangeClassifier classifier(ModelJudge.Judgement answer) {
        return new ChangeClassifier((tenant, classification, changes) -> {
            asked.add(changes);
            return answer;
        }, 20);
    }

    @Test
    void hardRulesDecideWithoutTheModel() {
        Verdict verdict = classifier(new ModelJudge.Judgement(false, "x")).classify("acme", Classification.INTERNAL,
                List.of(Change.modified("Zwrot w ciągu 14 dni.", "Zwrot w ciągu 7 dni."), REWORDED));

        assertThat(verdict.material()).isTrue();
        assertThat(verdict.reasons()).containsExactly(Reason.NUMBERS);
        assertThat(asked).isEmpty();
    }

    @Test
    void modelJudgesWhatTheRulesLeaveOpen() {
        Verdict verdict = classifier(new ModelJudge.Judgement(false, "Same obligation, other words"))
                .classify("acme", Classification.INTERNAL, List.of(REWORDED));

        assertThat(verdict.material()).isFalse();
        assertThat(verdict.justification()).isEqualTo("Same obligation, other words");
        assertThat(asked).containsExactly(List.of(REWORDED));
    }

    @Test
    void withoutAModelAPersonDecides() {
        var classifier = new ChangeClassifier((tenant, classification, changes) -> {
            throw new ModelJudge.ModelUnavailableException("down", null);
        }, 20);

        Verdict verdict = classifier.classify("acme", Classification.INTERNAL, List.of(REWORDED));

        assertThat(verdict.material()).isTrue();
        assertThat(verdict.reasons()).containsExactly(Reason.UNASSESSED);
    }

    @Test
    void readsTheModelAnswer() {
        var judge = new GatewayModelJudge(null, null, JsonMapper.builder().build());

        assertThat(judge.parse("Sure. {\"material\": true, \"justification\": \"Deadline moved\"}"))
                .isEqualTo(new ModelJudge.Judgement(true, "Deadline moved"));
    }
}
