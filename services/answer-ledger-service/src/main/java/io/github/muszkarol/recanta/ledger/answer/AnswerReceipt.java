package io.github.muszkarol.recanta.ledger.answer;

/** @param contentStored whether the question and answer text are kept for remediation */
public record AnswerReceipt(String answerId, String receipt, boolean citationOutsideRetrieval,
        boolean contentStored) {}
