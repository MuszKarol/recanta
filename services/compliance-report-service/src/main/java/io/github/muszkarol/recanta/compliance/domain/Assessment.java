package io.github.muszkarol.recanta.compliance.domain;

import io.github.muszkarol.recanta.contracts.model.BreachRisk;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The DPO's part of a report: likely consequences (Art. 33(3)(c)), measures proposed (Art. 33(3)(d)), the contact
 * point (Art. 33(3)(b)) and, for a late notification, the reasons for the delay (Art. 33(1)).
 */
public record Assessment(
        BreachRisk risk,
        String consequences,
        String measuresProposed,
        String dpoContact,
        @Nullable String delayReason,
        String assessedBy,
        Instant assessedAt) {

    public Assessment {
        if (risk == null) {
            throw new ComplianceException(ComplianceException.Code.INVALID, "risk is required");
        }
        if (blank(consequences) || blank(measuresProposed) || blank(dpoContact)) {
            throw new ComplianceException(ComplianceException.Code.INVALID,
                    "consequences, measuresProposed and dpoContact are required");
        }
        delayReason = blank(delayReason) ? null : delayReason.strip();
    }

    static boolean blank(@Nullable String s) {
        return s == null || s.isBlank();
    }
}
