package io.github.muszkarol.recanta.ledger.content;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Stored form of {@link AnswerContent}: ciphertexts only.
 *
 * @param purpose the purpose claim of the token the answer was reported with
 */
public record SealedContent(String answerId, String tenantId, @Nullable String questionCiphertext,
        String answerCiphertext, @Nullable String purpose, Instant storedAt, Instant expiresAt) {}
