package io.github.muszkarol.recanta.ledger.content;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Stored form of {@link AnswerContent}: ciphertexts only. */
public record SealedContent(String answerId, String tenantId, @Nullable String questionCiphertext,
        String answerCiphertext, Instant storedAt, Instant expiresAt) {}
