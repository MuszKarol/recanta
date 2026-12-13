package io.github.muszkarol.recanta.recall.domain;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApprovalPolicyTest {

    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void oneStewardIsEnoughBelowHighSeverity() {
        assertThat(ApprovalPolicy.satisfied(Severity.MEDIUM, List.of(approval("s", ApprovalRole.STEWARD)))).isTrue();
        assertThat(ApprovalPolicy.satisfied(Severity.LOW, List.of())).isFalse();
    }

    @Test
    void highSeverityNeedsTwoDifferentPeople() {
        var steward = approval("s", ApprovalRole.STEWARD);
        assertThat(ApprovalPolicy.satisfied(Severity.HIGH, List.of(steward))).isFalse();
        assertThat(ApprovalPolicy.satisfied(Severity.HIGH, List.of(steward, approval("s", ApprovalRole.SPACE_OWNER))))
                .isFalse();
        assertThat(ApprovalPolicy.satisfied(Severity.HIGH, List.of(steward, approval("o", ApprovalRole.SPACE_OWNER))))
                .isTrue();
    }

    @Test
    void criticalNeedsTheDpo() {
        assertThat(ApprovalPolicy.required(Severity.CRITICAL)).containsExactlyInAnyOrder(ApprovalRole.STEWARD,
                ApprovalRole.DPO);
    }

    @Test
    void nextRoleIsTheFirstOpenRoleThePersonHolds() {
        var held = EnumSet.of(ApprovalRole.STEWARD, ApprovalRole.SPACE_OWNER);
        assertThat(ApprovalPolicy.nextRole(Severity.HIGH, List.of(), held)).isEqualTo(ApprovalRole.STEWARD);
        assertThat(ApprovalPolicy.nextRole(Severity.HIGH, List.of(approval("s", ApprovalRole.STEWARD)), held))
                .isEqualTo(ApprovalRole.SPACE_OWNER);
        assertThat(ApprovalPolicy.nextRole(Severity.CRITICAL, List.of(approval("s", ApprovalRole.STEWARD)), held))
                .isNull();
    }

    @Test
    void plansFollowTheRecallType() {
        assertThat(RecallPlan.of(RecallType.OUTDATED).contain()).isFalse();
        RecallPlan leak = RecallPlan.of(RecallType.LEAK);
        assertThat(leak.freezeSpaces()).isTrue();
        assertThat(leak.breachClock()).isTrue();
    }

    private static Approval approval(String actor, ApprovalRole role) {
        return new Approval(actor, role, AT);
    }
}
