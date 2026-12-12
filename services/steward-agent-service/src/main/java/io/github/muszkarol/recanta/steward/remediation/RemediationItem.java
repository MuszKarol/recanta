package io.github.muszkarol.recanta.steward.remediation;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Texts are ciphertexts of {@code ContentCipher}; they are decrypted only for stewards and recall-service. */
public record RemediationItem(
        String runId,
        String answerId,
        String tenantId,
        ItemOutcome outcome,
        @Nullable String note,
        @Nullable String questionCt,
        @Nullable String originalCt,
        @Nullable String correctedCt,
        boolean excluded,
        Instant createdAt) {

    public boolean corrects() {
        return outcome == ItemOutcome.CHANGED && !excluded && correctedCt != null;
    }
}
