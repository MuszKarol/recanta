package io.github.muszkarol.recanta.grants.domain;

/** Reasons the system sets, so it lifts only its own suspensions and never a steward's. */
public final class SuspensionReasons {

    public static final String AGENT_SUSPENDED = "AGENT_SUSPENDED";

    private SuspensionReasons() {}

    public static String revocationOverdue(String revocationId) {
        return "REVOCATION_OVERDUE:" + revocationId;
    }
}
