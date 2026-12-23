package io.github.muszkarol.recanta.recall.domain;

import io.github.muszkarol.recanta.contracts.model.Severity;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** Who must approve a recall of a given severity; each role needs a different person. */
public final class ApprovalPolicy {

    private ApprovalPolicy() {}

    public static Set<ApprovalRole> required(Severity severity) {
        return switch (severity) {
            case LOW, MEDIUM -> EnumSet.of(ApprovalRole.STEWARD);
            case HIGH -> EnumSet.of(ApprovalRole.STEWARD, ApprovalRole.SPACE_OWNER);
            case CRITICAL -> EnumSet.of(ApprovalRole.STEWARD, ApprovalRole.DPO);
        };
    }

    public static boolean satisfied(Severity severity, Collection<Approval> approvals) {
        Set<ApprovalRole> covered = EnumSet.noneOf(ApprovalRole.class);
        Set<String> actors = new HashSet<>();
        for (Approval a : approvals) {
            if (actors.add(a.actorId())) {
                covered.add(a.role());
            }
        }
        return covered.containsAll(required(severity));
    }

    /**
     * The role an approver fills next: the first required role that is still open and that the person holds.
     * Returns null when the person cannot add anything.
     */
    public static ApprovalRole nextRole(Severity severity, Collection<Approval> approvals, Set<ApprovalRole> held) {
        Set<ApprovalRole> open = EnumSet.copyOf(required(severity));
        approvals.forEach(a -> open.remove(a.role()));
        for (ApprovalRole role : ApprovalRole.values()) {
            if (open.contains(role) && held.contains(role)) {
                return role;
            }
        }
        return null;
    }
}
