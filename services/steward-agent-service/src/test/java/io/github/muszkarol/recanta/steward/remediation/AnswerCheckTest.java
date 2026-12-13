package io.github.muszkarol.recanta.steward.remediation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class AnswerCheckTest {

    final GatewayAnswerWriter writer = new GatewayAnswerWriter(RestClient.create(), null, JsonMapper.builder().build());

    @Test
    void readsTheVerdictAroundChatter() {
        var c = writer.parse("Sure: {\"changed\": true, \"justification\": \"New deadline\"} done");
        assertThat(c.changed()).isTrue();
        assertThat(c.justification()).isEqualTo("New deadline");
    }

    @Test
    void anAnswerWithoutVerdictIsAModelFailure() {
        assertThatThrownBy(() -> writer.parse("I think it changed"))
                .isInstanceOf(RemediationPorts.ModelFailure.class);
        assertThatThrownBy(() -> writer.parse("{\"justification\": \"x\"}"))
                .isInstanceOf(RemediationPorts.ModelFailure.class);
    }

    @Test
    void figuresCompareAmountsAndPercentages() {
        assertThat(Figures.differ("Refunds within 14 days.", "Refunds within 30 days.")).isTrue();
        assertThat(Figures.differ("VAT is 23 %.", "The VAT rate is 23%.")).isFalse();
        assertThat(Figures.differ("Costs 1,5 EUR", "Costs 1.5 EUR")).isFalse();
        assertThat(Figures.differ("Ask your lead.", "Your team lead decides.")).isFalse();
    }
}
