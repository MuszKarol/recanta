package io.github.muszkarol.recanta.sdk.model;

/**
 * @param receipt                  signed JWS to attach to the artifact, for example in a ticket footer
 * @param citationOutsideRetrieval true when the server flagged a citation for review
 */
public record AnswerReceipt(String answerId, String receipt, boolean citationOutsideRetrieval) {}
