package io.github.muszkarol.recanta.ledger.content;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Stored form of {@link AnswerContent}: ciphertexts only.
 *
 * @param purpose    the purpose claim of the token the answer was reported with
 * @param onBehalfOf the user the agent acted for, or null when it acted on its own
 */
public record SealedContent(String answerId, String tenantId, @Nullable String questionCiphertext,
        String answerCiphertext, @Nullable String purpose, @Nullable String onBehalfOf, Instant storedAt,
        Instant expiresAt) {}
