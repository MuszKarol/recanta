package io.github.muszkarol.recanta.ledger.content;

import org.jspecify.annotations.Nullable;

/** Plain question and answer text as an agent reported it. */
public record AnswerContent(@Nullable String question, String answer) {}
